package comedorapp.server.push

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.slf4j.Logger
import java.io.File
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.PKCS8EncodedKeySpec
import java.time.Duration
import java.util.Base64

/**
 * Cliente de Firebase Cloud Messaging (HTTP v1).
 *
 * Autenticación OAuth2 con cuenta de servicio sin dependencias adicionales: se firma
 * un JWT RS256 con la llave privada del JSON y se intercambia por un access token.
 * El `project_id` se toma del propio JSON de la cuenta de servicio.
 *
 * Si la variable `FCM_SERVICE_ACCOUNT_JSON` falta o es inválida, [crear] devuelve un
 * cliente inerte y registra un aviso; el servidor y los pedidos siguen funcionando.
 */
class FcmService private constructor(
    private val projectId: String,
    private val clientEmail: String,
    private val tokenUri: String,
    private val privateKey: PrivateKey,
    private val logger: Logger,
) : FcmClient {

    private val json = Json { ignoreUnknownKeys = true }
    private val http = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(15))
        .build()

    private val tokenMutex = Mutex()

    @Volatile
    private var accessToken: String? = null

    @Volatile
    private var accessTokenExpiraEnMs: Long = 0

    override val disponible: Boolean = true

    override suspend fun enviar(
        token: String,
        titulo: String,
        cuerpo: String,
        datos: Map<String, String>,
    ): ResultadoEnvioFcm = withContext(Dispatchers.IO) {
        try {
            val bearer = tokenAcceso()
            val payload = buildJsonObject {
                putJsonObject("message") {
                    put("token", token)
                    putJsonObject("notification") {
                        put("title", titulo)
                        put("body", cuerpo)
                    }
                    putJsonObject("data") {
                        datos.forEach { (clave, valor) -> put(clave, valor) }
                    }
                    putJsonObject("android") {
                        put("priority", "HIGH")
                        putJsonObject("notification") {
                            put("channel_id", "Pedidos")
                            put("sound", "default")
                        }
                    }
                }
            }.toString()

            val request = HttpRequest.newBuilder()
                .uri(URI.create("https://fcm.googleapis.com/v1/projects/$projectId/messages:send"))
                .timeout(Duration.ofSeconds(20))
                .header("Authorization", "Bearer $bearer")
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                .build()

            val response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
            if (response.statusCode() in 200..299) {
                ResultadoEnvioFcm.Enviado
            } else {
                clasificarError(response.statusCode(), response.body())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.warn("FCM: no se pudo enviar la notificación: ${e.message}")
            ResultadoEnvioFcm.Error(e.message ?: "Error desconocido al enviar a FCM")
        }
    }

    private suspend fun tokenAcceso(): String = tokenMutex.withLock {
        val actual = accessToken
        val ahora = System.currentTimeMillis()
        if (actual != null && ahora < accessTokenExpiraEnMs - 60_000) return actual

        val assertion = crearJwt()
        val form = "grant_type=" +
            URLEncoder.encode("urn:ietf:params:oauth:grant-type:jwt-bearer", StandardCharsets.UTF_8) +
            "&assertion=" + URLEncoder.encode(assertion, StandardCharsets.UTF_8)

        val request = HttpRequest.newBuilder()
            .uri(URI.create(tokenUri))
            .timeout(Duration.ofSeconds(20))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(form, StandardCharsets.UTF_8))
            .build()

        val response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
        if (response.statusCode() !in 200..299) {
            throw IllegalStateException("OAuth2 de Firebase respondió ${response.statusCode()}")
        }
        val tokenResponse = json.decodeFromString(OAuthTokenResponse.serializer(), response.body())
        accessToken = tokenResponse.accessToken
        accessTokenExpiraEnMs = ahora + (tokenResponse.expiresIn * 1000)
        tokenResponse.accessToken
    }

    private fun crearJwt(): String {
        val ahoraSegundos = System.currentTimeMillis() / 1000
        val header = """{"alg":"RS256","typ":"JWT"}"""
        val claims = buildJsonObject {
            put("iss", clientEmail)
            put("scope", SCOPE_FCM)
            put("aud", tokenUri)
            put("iat", ahoraSegundos)
            put("exp", ahoraSegundos + 3600)
        }.toString()

        val sinFirma = "${base64Url(header.toByteArray(StandardCharsets.UTF_8))}." +
            base64Url(claims.toByteArray(StandardCharsets.UTF_8))
        val firma = Signature.getInstance("SHA256withRSA").run {
            initSign(privateKey)
            update(sinFirma.toByteArray(StandardCharsets.UTF_8))
            sign()
        }
        return "$sinFirma.${base64Url(firma)}"
    }

    private fun clasificarError(statusCode: Int, cuerpo: String): ResultadoEnvioFcm {
        val error = runCatching {
            json.parseToJsonElement(cuerpo).jsonObject["error"]?.jsonObject
        }.getOrNull()

        val estado = error?.get("status")?.jsonPrimitive?.contentOrNull
        val mensaje = error?.get("message")?.jsonPrimitive?.contentOrNull
        val codigos = runCatching {
            error?.get("details")?.jsonArray?.mapNotNull {
                it.jsonObject["errorCode"]?.jsonPrimitive?.contentOrNull
            }.orEmpty()
        }.getOrDefault(emptyList())

        val tokenInvalido = statusCode == 404 ||
            estado == "NOT_FOUND" ||
            codigos.any { it == "UNREGISTERED" || it == "INVALID_ARGUMENT" } ||
            mensaje?.contains("registration token", ignoreCase = true) == true

        return if (tokenInvalido) {
            logger.warn("FCM: token inválido (HTTP $statusCode). Se eliminará de dispositivos.")
            ResultadoEnvioFcm.TokenInvalido
        } else {
            logger.warn("FCM: error HTTP $statusCode ${estado ?: ""}: ${mensaje ?: "sin detalle"}")
            ResultadoEnvioFcm.Error(mensaje ?: "FCM respondió HTTP $statusCode")
        }
    }

    companion object {
        private const val SCOPE_FCM = "https://www.googleapis.com/auth/firebase.messaging"
        private const val TOKEN_URI_DEFAULT = "https://oauth2.googleapis.com/token"

        @Serializable
        private data class ServiceAccount(
            @SerialName("project_id") val projectId: String = "",
            @SerialName("client_email") val clientEmail: String = "",
            @SerialName("private_key") val privateKey: String = "",
            @SerialName("token_uri") val tokenUri: String = TOKEN_URI_DEFAULT,
        )

        private data class CredencialInterpretada(
            val json: String,
            val formato: String,
        )

        @Serializable
        private data class OAuthTokenResponse(
            @SerialName("access_token") val accessToken: String,
            @SerialName("expires_in") val expiresIn: Long = 3600,
        )

        /** Lee la credencial desde la variable de entorno y nunca lanza una excepción. */
        fun fromEnv(logger: Logger): FcmClient = crear(System.getenv("FCM_SERVICE_ACCOUNT_JSON"), logger)

        /**
         * Acepta una ruta a archivo o el contenido JSON completo. Devuelve
         * [FcmNoConfigurado] si el valor falta, no se puede leer o es inválido.
         */
        fun crear(valor: String?, logger: Logger): FcmClient {
            val raw = valor?.trim()
            if (raw.isNullOrBlank()) {
                logger.warn("FCM deshabilitado: FCM_SERVICE_ACCOUNT_JSON no está definido o está vacío. El servidor seguirá funcionando sin push.")
                return FcmNoConfigurado
            }

            val credencial = interpretar(raw, logger) ?: return FcmNoConfigurado

            val cuenta = runCatching {
                Json { ignoreUnknownKeys = true }.decodeFromString(ServiceAccount.serializer(), credencial.json)
            }.getOrElse { e ->
                logger.warn("FCM deshabilitado: el JSON de cuenta de servicio es inválido (${e.message}).")
                return FcmNoConfigurado
            }

            val faltantes = buildList {
                if (cuenta.projectId.isBlank()) add("project_id")
                if (cuenta.clientEmail.isBlank()) add("client_email")
                if (cuenta.privateKey.isBlank()) add("private_key")
            }
            if (faltantes.isNotEmpty()) {
                logger.warn("FCM deshabilitado: faltan campos obligatorios en la cuenta de servicio: ${faltantes.joinToString(", ")}.")
                return FcmNoConfigurado
            }

            val llave = runCatching { parsearLlavePrivada(cuenta.privateKey) }.getOrElse { e ->
                logger.warn("FCM deshabilitado: no se pudo interpretar private_key (${e.javaClass.simpleName}).")
                return FcmNoConfigurado
            }

            logger.info("FCM configurado (formato: ${credencial.formato}, proyecto: ${cuenta.projectId}).")
            return FcmService(
                projectId = cuenta.projectId,
                clientEmail = cuenta.clientEmail,
                tokenUri = cuenta.tokenUri.ifBlank { TOKEN_URI_DEFAULT },
                privateKey = llave,
                logger = logger,
            )
        }

        /**
         * Detecta el formato de la variable: JSON directo, JSON entre comillas externas,
         * ruta a archivo o contenido Base64. Devuelve `null` (y registra el motivo) si no
         * es utilizable. Nunca registra el valor recibido para no filtrar la llave.
         */
        private fun interpretar(raw: String, logger: Logger): CredencialInterpretada? {
            // Parece un JSON al que le falta la llave inicial "{" (Railway puede recortarla al pegar).
            if (raw.startsWith("\"type\"")) {
                logger.warn(
                    "FCM deshabilitado: FCM_SERVICE_ACCOUNT_JSON parece recortado " +
                        "(empieza con \"type\" y le falta la llave inicial \"{\"). " +
                        "Se recomienda guardar el JSON en Base64 (una sola línea) y pegar ese valor.",
                )
                return null
            }

            if (raw.startsWith("{")) {
                return CredencialInterpretada(raw, "json")
            }

            // JSON envuelto en comillas externas, por ejemplo "\"type\": ..." o "\"{\\\"type\\\": ...}\"".
            if (raw.startsWith("\"")) {
                val sinComillas = runCatching {
                    Json.parseToJsonElement(raw).jsonPrimitive.content.trim()
                }.getOrNull()
                    ?: if (raw.endsWith("\"") && raw.length >= 2) raw.substring(1, raw.length - 1).trim() else null
                if (sinComillas != null && sinComillas.startsWith("{")) {
                    return CredencialInterpretada(sinComillas, "json-entre-comillas")
                }
                if (sinComillas != null && sinComillas.startsWith("\"type\"")) {
                    logger.warn(
                        "FCM deshabilitado: FCM_SERVICE_ACCOUNT_JSON parece recortado " +
                            "(empieza con \"type\" y le falta la llave inicial \"{\"). " +
                            "Se recomienda guardar el JSON en Base64 (una sola línea) y pegar ese valor.",
                    )
                    return null
                }
                logger.warn("FCM deshabilitado: el valor de FCM_SERVICE_ACCOUNT_JSON está entre comillas pero no contiene un JSON válido.")
                return null
            }

            // Ruta a un archivo existente (uso local).
            val archivo = File(raw)
            if (archivo.isFile) {
                val contenido = runCatching { archivo.readText().trim() }.getOrElse {
                    logger.warn("FCM deshabilitado: no se pudo leer el archivo indicado en FCM_SERVICE_ACCOUNT_JSON.")
                    return null
                }
                return CredencialInterpretada(contenido, "archivo")
            }

            // Base64 en una sola línea que decodifica a un JSON de cuenta de servicio.
            val decodificado = runCatching {
                val limpio = raw.filterNot { it.isWhitespace() }
                val bytes = Base64.getDecoder().decode(limpio)
                val texto = String(bytes, StandardCharsets.UTF_8).trim()
                if (!texto.startsWith("{")) return@runCatching null
                Json.parseToJsonElement(texto)
                texto
            }.getOrNull()
            if (decodificado != null) {
                return CredencialInterpretada(decodificado, "base64")
            }

            logger.warn(
                "FCM deshabilitado: FCM_SERVICE_ACCOUNT_JSON no es un JSON, " +
                    "un archivo legible ni Base64 válido que contenga un JSON.",
            )
            return null
        }

        private fun parsearLlavePrivada(pem: String): PrivateKey {
            val limpia = pem
                .replace("\\n", "\n")
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .filterNot { it.isWhitespace() }
            val bytes = Base64.getDecoder().decode(limpia)
            return KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(bytes))
        }

        private fun base64Url(bytes: ByteArray): String =
            Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }
}
