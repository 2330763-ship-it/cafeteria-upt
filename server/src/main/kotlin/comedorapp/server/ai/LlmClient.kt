package comedorapp.server.ai

import comedorapp.server.auth.ApiException
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.Logger
import org.slf4j.LoggerFactory

/** Un turno previo de la conversación, ya normalizado al rol del proveedor. */
data class TurnoLlm(val rol: String, val contenido: String)

/** Respuesta del LLM: texto libre y los ids que propone (aún sin validar). */
data class RespuestaLlm(val texto: String, val productosSugeridos: List<Int> = emptyList())

/**
 * Contrato del proveedor de IA. Se inyecta para poder probar el asistente con un
 * cliente falso sin llamar a la red.
 */
interface LlmClient {
    /** False si falta LA llave: el endpoint responde 503 y el servidor sigue operando. */
    val configurado: Boolean

    suspend fun responder(
        systemPrompt: String,
        historial: List<TurnoLlm>,
        mensaje: String,
    ): RespuestaLlm
}

/** Implementación usada cuando no hay `LLM_API_KEY`. */
object SinConfigurarLlm : LlmClient {
    override val configurado = false

    override suspend fun responder(
        systemPrompt: String,
        historial: List<TurnoLlm>,
        mensaje: String,
    ): RespuestaLlm = throw ApiException(
        HttpStatusCode.ServiceUnavailable,
        "El asistente no está configurado en el servidor.",
        "LLM_NOT_CONFIGURED",
    )
}

/**
 * Cliente de la API REST de Gemini (`generateContent`) usando Ktor Client.
 *
 * La llave viaja SIEMPRE en el encabezado `x-goog-api-key`, nunca en la URL ni
 * en los logs. El modelo se toma de `LLM_MODEL`.
 */
class GeminiLlmClient(
    private val apiKey: String,
    private val model: String,
    private val logger: Logger = LoggerFactory.getLogger(GeminiLlmClient::class.java),
    private val client: HttpClient = crearCliente(),
) : LlmClient {
    override val configurado = true

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    override suspend fun responder(
        systemPrompt: String,
        historial: List<TurnoLlm>,
        mensaje: String,
    ): RespuestaLlm {
        val contents = historial.map { turno ->
            PeticionContenido(
                role = if (turno.rol == "model") "model" else "user",
                parts = listOf(PeticionParte(turno.contenido)),
            )
        } + PeticionContenido(role = "user", parts = listOf(PeticionParte(mensaje)))

        val cuerpo = PeticionGemini(
            contents = contents,
            systemInstruction = PeticionInstruccion(parts = listOf(PeticionParte(systemPrompt))),
            generationConfig = ConfiguracionGeneracion(),
        )

        // El modelo va en la ruta; la llave NO.
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
        val textoRespuesta = try {
            val respuesta = client.post(url) {
                header("x-goog-api-key", apiKey)
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(PeticionGemini.serializer(), cuerpo))
            }

            when {
                respuesta.status.isSuccess() -> leerTexto(respuesta.bodyAsText())
                respuesta.status == HttpStatusCode.Unauthorized ||
                    respuesta.status == HttpStatusCode.Forbidden -> {
                    logger.error("Gemini rechazó la llave del asistente (HTTP ${respuesta.status.value}). Revisa LLM_API_KEY.")
                    throw ApiException(
                        HttpStatusCode.BadGateway,
                        "El asistente no está disponible: la llave configurada no es válida.",
                        "LLM_AUTH",
                    )
                }

                respuesta.status == HttpStatusCode.NotFound -> {
                    logger.error(
                        "Gemini respondió 404 para el modelo \"$model\". " +
                            "Revisa la variable LLM_MODEL.",
                    )
                    throw ApiException(
                        HttpStatusCode.BadGateway,
                        "El modelo del asistente no existe. Revisa la variable LLM_MODEL en el servidor.",
                        "LLM_MODEL",
                    )
                }

                respuesta.status == HttpStatusCode.TooManyRequests -> {
                    logger.warn("Gemini respondió 429: límite de uso del proveedor.")
                    throw ApiException(
                        HttpStatusCode.TooManyRequests,
                        "El asistente está recibiendo muchas solicitudes. Intenta de nuevo en un momento.",
                        "LLM_RATE_LIMIT",
                    )
                }

                else -> {
                    logger.error("Gemini respondió HTTP ${respuesta.status.value} en el asistente.")
                    throw ApiException(
                        HttpStatusCode.BadGateway,
                        "El asistente tuvo un problema. Inténtalo de nuevo más tarde.",
                        "LLM_ERROR",
                    )
                }
            }
        } catch (e: ApiException) {
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // Nunca se registra la llave; solo el motivo de red.
            logger.error("No se pudo contactar a Gemini: ${e::class.simpleName}")
            throw ApiException(
                HttpStatusCode.ServiceUnavailable,
                "No se pudo contactar al asistente. Revisa la conexión e inténtalo de nuevo.",
                "LLM_NETWORK",
            )
        }

        return interpretar(textoRespuesta)
    }

    /** Extrae el texto de `candidates[0].content.parts[*]`. */
    private fun leerTexto(cuerpo: String): String {
        val respuesta = runCatching {
            json.decodeFromString(RespuestaGemini.serializer(), cuerpo)
        }.getOrNull()

        val texto = respuesta?.candidates
            ?.firstOrNull()
            ?.content
            ?.parts
            ?.mapNotNull { it.text }
            ?.joinToString("\n")
            ?.trim()

        if (texto.isNullOrBlank()) {
            logger.error("Gemini devolvió una respuesta sin texto utilizable.")
            throw ApiException(
                HttpStatusCode.BadGateway,
                "El asistente no devolvió una respuesta. Inténtalo de nuevo.",
                "LLM_EMPTY",
            )
        }
        return texto
    }

    /**
     * Si el modelo respetó el JSON pedido, usa `respuesta` y `productosSugeridos`.
     * Si no, devuelve el texto plano sin sugerencias (degradación segura).
     */
    private fun interpretar(texto: String): RespuestaLlm {
        var limpio = texto.trim()
        if (limpio.startsWith("```")) {
            limpio = limpio.removePrefix("```json").removePrefix("```").trim()
            if (limpio.endsWith("```")) limpio = limpio.dropLast(3).trim()
        }
        val inicio = limpio.indexOf('{')
        val fin = limpio.lastIndexOf('}')
        if (inicio >= 0 && fin > inicio) {
            val candidato = limpio.substring(inicio, fin + 1)
            val estructurada = runCatching {
                json.decodeFromString(RespuestaEstructurada.serializer(), candidato)
            }.getOrNull()
            val mensaje = estructurada?.respuesta?.trim()
            if (!mensaje.isNullOrBlank()) {
                return RespuestaLlm(mensaje, estructurada.productosSugeridos.distinct())
            }
        }
        return RespuestaLlm(limpio, emptyList())
    }

    private companion object {
        fun crearCliente(): HttpClient = HttpClient(OkHttp) {
            expectSuccess = false
            install(HttpTimeout) {
                requestTimeoutMillis = 20_000
                connectTimeoutMillis = 10_000
                socketTimeoutMillis = 20_000
            }
        }
    }
}

// ---------- Contratos internos de Gemini ----------

@Serializable
private data class PeticionParte(val text: String)

@Serializable
private data class PeticionContenido(val role: String, val parts: List<PeticionParte>)

@Serializable
private data class PeticionInstruccion(val parts: List<PeticionParte>)

@Serializable
private data class ConfiguracionGeneracion(
    val temperature: Double = 0.4,
    val maxOutputTokens: Int = 600,
)

@Serializable
private data class PeticionGemini(
    val contents: List<PeticionContenido>,
    val systemInstruction: PeticionInstruccion? = null,
    val generationConfig: ConfiguracionGeneracion = ConfiguracionGeneracion(),
)

@Serializable
private data class RespuestaParte(val text: String? = null)

@Serializable
private data class RespuestaContenido(val parts: List<RespuestaParte> = emptyList())

@Serializable
private data class RespuestaCandidato(val content: RespuestaContenido? = null)

@Serializable
private data class RespuestaGemini(val candidates: List<RespuestaCandidato> = emptyList())

@Serializable
private data class RespuestaEstructurada(
    val respuesta: String = "",
    val productosSugeridos: List<Int> = emptyList(),
)
