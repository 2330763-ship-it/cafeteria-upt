package comedorapp.server

import comedorapp.server.ai.LlmClient
import comedorapp.server.ai.RespuestaLlm
import comedorapp.server.ai.SinConfigurarLlm
import comedorapp.server.ai.TurnoLlm
import comedorapp.server.auth.ApiException
import comedorapp.server.auth.JwtConfig
import comedorapp.server.config.AppConfig
import comedorapp.server.db.DatabaseFactory
import comedorapp.server.db.SeedData
import comedorapp.server.db.tables.ProductosTable
import comedorapp.server.routes.asistenteRoutes
import comedorapp.server.routes.authRoutes
import comedorapp.server.routes.menuRoutes
import comedorapp.server.routes.pedidoRoutes
import comedorapp.server.services.AsistenteService
import comedorapp.server.services.AuthService
import comedorapp.server.services.MenuService
import comedorapp.server.services.PedidoService
import comedorapp.server.services.ReputacionService
import comedorapp.shared.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.plugins.statuspages.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.testing.*
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.update
import java.util.UUID
import kotlin.test.*

class AsistenteIntegrationTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private class FakeLlm(override val configurado: Boolean = true) : LlmClient {
        var respuesta = RespuestaLlm("Te recomiendo algo rico.")
        var ultimoPrompt: String = ""
        var ultimoHistorial: List<TurnoLlm> = emptyList()
        var ultimoMensaje: String = ""

        override suspend fun responder(
            systemPrompt: String,
            historial: List<TurnoLlm>,
            mensaje: String,
        ): RespuestaLlm {
            ultimoPrompt = systemPrompt
            ultimoHistorial = historial
            ultimoMensaje = mensaje
            return respuesta
        }
    }

    private val fake = FakeLlm()
    private var reloj: Instant = Clock.System.now()

    private fun testConfig() = AppConfig(
        jwtSecret = "test-secret-very-long-for-jwt-1234567890",
        jwtIssuer = "comedorapp-test",
        jwtAudience = "comedorapp-app",
        jwtRealm = "comedorapp",
        confirmacionMinutos = 5,
        limiteRecogidaMinutos = 30,
    )

    private fun setupDb() {
        val name = "test_${UUID.randomUUID().toString().replace("-", "")}"
        val db = Database.connect(
            url = "jdbc:h2:mem:$name;MODE=MYSQL;DB_CLOSE_DELAY=-1;",
            driver = "org.h2.Driver",
            user = "sa",
            password = "",
        )
        DatabaseFactory.initWithDatabase(db)
        SeedData.insertIfEmpty()
    }

    private fun Application.testModule(llm: LlmClient = fake) {
        val config = testConfig()
        val jwtConfig = JwtConfig(config)
        install(ContentNegotiation) { json(json) }
        install(StatusPages) {
            exception<ApiException> { call, cause ->
                call.respondText(
                    json.encodeToString(
                        ApiError.serializer(),
                        ApiError(error = cause.message, codigo = cause.codigo ?: "ERROR"),
                    ),
                    ContentType.Application.Json,
                    cause.status,
                )
            }
        }
        install(Authentication) {
            jwt("auth-jwt") {
                realm = jwtConfig.realm
                verifier(jwtConfig.verifier)
                validate { credential ->
                    val userId = credential.payload.getClaim("userId").asInt()
                    val rol = credential.payload.getClaim("rol").asString()
                    if (userId != null && !rol.isNullOrBlank()) JWTPrincipal(credential.payload) else null
                }
                challenge { _, _ ->
                    call.respondText(
                        json.encodeToString(ApiError.serializer(), ApiError(error = "No autenticado", codigo = "UNAUTHORIZED")),
                        ContentType.Application.Json,
                        HttpStatusCode.Unauthorized,
                    )
                }
            }
        }
        val auth = AuthService(jwtConfig)
        val menu = MenuService()
        val pedidos = PedidoService(config, ReputacionService())
        val asistente = AsistenteService(llm, menu, pedidos) { reloj }
        routing {
            authRoutes(auth)
            menuRoutes(menu)
            pedidoRoutes(pedidos)
            asistenteRoutes(asistente)
        }
    }

    private suspend fun ApplicationTestBuilder.login(correo: String, password: String): AuthResponse {
        val res = client.post("/auth/login") {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(LoginRequest.serializer(), LoginRequest(correo, password)))
        }
        assertEquals(HttpStatusCode.OK, res.status, "Login falló: ${res.bodyAsText()}")
        return json.decodeFromString(AuthResponse.serializer(), res.bodyAsText())
    }

    private fun HttpRequestBuilder.bearer(token: String) {
        header(HttpHeaders.Authorization, "Bearer $token")
    }

    private suspend fun ApplicationTestBuilder.preguntar(
        token: String?,
        mensaje: String,
        historial: List<ChatAsistenteTurno> = emptyList(),
    ): HttpResponse = client.post("/asistente/chat") {
        token?.let { bearer(it) }
        contentType(ContentType.Application.Json)
        setBody(
            json.encodeToString(
                ChatAsistenteRequest.serializer(),
                ChatAsistenteRequest(mensaje = mensaje, historial = historial),
            ),
        )
    }

    private fun avanzar(segundos: Long) {
        reloj = reloj.plus(segundos, DateTimeUnit.SECOND, TimeZone.UTC)
    }

    @Test
    fun `el prompt incluye el menu real y descarta ids inexistentes`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")
        fake.respuesta = RespuestaLlm("Con $50 te alcanza el vaso de fruta.", listOf(1, 999_999))

        val res = preguntar(alumno.token, "Tengo \$50 y 10 minutos")
        assertEquals(HttpStatusCode.OK, res.status, res.bodyAsText())

        // El prompt se arma en el servidor con el menú real y las reglas del negocio.
        assertTrue(fake.ultimoPrompt.contains("MENÚ ACTUAL"))
        assertTrue(fake.ultimoPrompt.contains("Vaso de fruta"), "Debe incluir productos reales del seed")
        assertTrue(fake.ultimoPrompt.contains("efectivo"), "Debe incluir la regla de pago en efectivo")
        assertTrue(fake.ultimoPrompt.contains("5 minutos"), "Debe incluir la ventana de confirmación")
        assertTrue(fake.ultimoPrompt.contains("30 minutos"), "Debe incluir el límite de recogida")
        assertTrue(fake.ultimoPrompt.contains("NO crees"), "Debe prohibir crear pedidos")
        assertEquals("Tengo \$50 y 10 minutos", fake.ultimoMensaje)

        val respuesta = json.decodeFromString(ChatAsistenteResponse.serializer(), res.bodyAsText())
        assertEquals("Con $50 te alcanza el vaso de fruta.", respuesta.respuesta)
        assertEquals(listOf(1), respuesta.productosSugeridos.map { it.id })
    }

    @Test
    fun `descarta productos no disponibles o inexistentes`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")

        DatabaseFactory.dbQuery {
            ProductosTable.update({ ProductosTable.id eq 2 }) {
                it[ProductosTable.disponible] = false
            }
        }
        fake.respuesta = RespuestaLlm("Prueba", listOf(2, 999_999, 1))

        val res = preguntar(alumno.token, "¿Qué me recomiendas?")
        assertEquals(HttpStatusCode.OK, res.status, res.bodyAsText())

        val respuesta = json.decodeFromString(ChatAsistenteResponse.serializer(), res.bodyAsText())
        assertEquals(listOf(1), respuesta.productosSugeridos.map { it.id })
    }

    @Test
    fun `sin llave el asistente responde 503 y el resto del servidor sigue funcionando`() = testApplication {
        setupDb()
        application { testModule(SinConfigurarLlm) }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")

        val res = preguntar(alumno.token, "¿Cómo pago?")
        assertEquals(HttpStatusCode.ServiceUnavailable, res.status, res.bodyAsText())
        assertEquals(
            "LLM_NOT_CONFIGURED",
            json.decodeFromString(ApiError.serializer(), res.bodyAsText()).codigo,
        )

        // Otros endpoints siguen operando.
        val menu = client.get("/categorias")
        assertEquals(HttpStatusCode.OK, menu.status, menu.bodyAsText())
    }

    @Test
    fun `limita a diez peticiones por minuto por usuario`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")

        repeat(10) { indice ->
            avanzar(3)
            val ok = preguntar(alumno.token, "Pregunta $indice")
            assertEquals(HttpStatusCode.OK, ok.status, "Falló la petición $indice: ${ok.bodyAsText()}")
        }

        val excedida = preguntar(alumno.token, "Una más")
        assertEquals(HttpStatusCode.TooManyRequests, excedida.status, excedida.bodyAsText())
        assertEquals(
            "ASSISTANT_RATE_LIMIT",
            json.decodeFromString(ApiError.serializer(), excedida.bodyAsText()).codigo,
        )

        // Pasado el minuto, vuelve a permitir.
        avanzar(61)
        assertEquals(HttpStatusCode.OK, preguntar(alumno.token, "De nuevo").status)
    }

    @Test
    fun `respuesta no estructurada se entrega como texto plano sin sugerencias`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")
        fake.respuesta = RespuestaLlm("Claro, el pago es en efectivo al recoger.", emptyList())

        val res = preguntar(alumno.token, "¿Cómo pago?")
        assertEquals(HttpStatusCode.OK, res.status, res.bodyAsText())
        val respuesta = json.decodeFromString(ChatAsistenteResponse.serializer(), res.bodyAsText())
        assertEquals("Claro, el pago es en efectivo al recoger.", respuesta.respuesta)
        assertTrue(respuesta.productosSugeridos.isEmpty())
    }

    @Test
    fun `solo usa los ultimos seis turnos del historial`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")
        val historial = (1..8).map { ChatAsistenteTurno("usuario", "turno $it") }

        val res = preguntar(alumno.token, "¿Qué hay empaquetado?", historial)
        assertEquals(HttpStatusCode.OK, res.status, res.bodyAsText())
        assertEquals(6, fake.ultimoHistorial.size)
        assertEquals("turno 3", fake.ultimoHistorial.first().contenido)
    }

    @Test
    fun `valida el mensaje y exige autenticacion`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")

        val vacio = preguntar(alumno.token, "   ")
        assertEquals(HttpStatusCode.BadRequest, vacio.status, vacio.bodyAsText())
        assertEquals("EMPTY_MESSAGE", json.decodeFromString(ApiError.serializer(), vacio.bodyAsText()).codigo)

        val largo = preguntar(alumno.token, "a".repeat(301))
        assertEquals(HttpStatusCode.BadRequest, largo.status, largo.bodyAsText())
        assertEquals("MESSAGE_TOO_LONG", json.decodeFromString(ApiError.serializer(), largo.bodyAsText()).codigo)

        val sinToken = preguntar(null, "Hola")
        assertEquals(HttpStatusCode.Unauthorized, sinToken.status, sinToken.bodyAsText())
    }

    @Test
    fun `el menu del prompt incluye precios y tiempos reales`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")

        val productos = json.decodeFromString(
            ListSerializer(ProductoDto.serializer()),
            client.get("/productos").bodyAsText(),
        )
        val torta = productos.first { it.nombre.contains("Torta", ignoreCase = true) }

        preguntar(alumno.token, "¿Qué me recomiendas?")
        assertTrue(fake.ultimoPrompt.contains(torta.nombre))
        assertTrue(
            fake.ultimoPrompt.contains("${torta.id} | ${torta.nombre}"),
            "El menú del prompt debe listar id y nombre",
        )
        assertTrue(fake.ultimoPrompt.contains("min"))
    }
}
