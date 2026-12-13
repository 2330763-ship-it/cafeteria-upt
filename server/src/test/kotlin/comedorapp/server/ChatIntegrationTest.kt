package comedorapp.server

import comedorapp.server.auth.ApiException
import comedorapp.server.auth.JwtConfig
import comedorapp.server.config.AppConfig
import comedorapp.server.db.DatabaseFactory
import comedorapp.server.db.SeedData
import comedorapp.server.push.PedidoNotificaciones
import comedorapp.server.routes.authRoutes
import comedorapp.server.routes.empleadoRoutes
import comedorapp.server.routes.menuRoutes
import comedorapp.server.routes.pedidoRoutes
import comedorapp.server.services.*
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
import java.util.UUID
import kotlin.test.*

class ChatIntegrationTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private data class AvisoChat(
        val pedidoId: Int,
        val usuarioIdPropietario: Int,
        val estado: EstadoPedido,
        val texto: String,
        val remitenteEsEmpleado: Boolean,
    )

    private class FakeNotificaciones : PedidoNotificaciones {
        val chats = mutableListOf<AvisoChat>()
        override fun pedidoCreado(pedido: PedidoDto) = Unit
        override fun pedidoConfirmado(pedido: PedidoDto) = Unit
        override fun pedidoListo(pedido: PedidoDto) = Unit
        override fun recordatorioRecogida(pedido: PedidoDto) = Unit
        override fun pedidoNoRecogido(pedido: PedidoDto, estadoReputacion: ReputacionEstado) = Unit
        override fun canceladoSinConfirmar(pedido: PedidoDto, estadoReputacion: ReputacionEstado) = Unit
        override fun estudianteLlego(pedido: PedidoDto) = Unit
        override fun mensajeChat(
            pedidoId: Int,
            usuarioIdPropietario: Int,
            estado: EstadoPedido,
            texto: String,
            remitenteEsEmpleado: Boolean,
        ) {
            chats += AvisoChat(pedidoId, usuarioIdPropietario, estado, texto, remitenteEsEmpleado)
        }
    }

    private val notificaciones = FakeNotificaciones()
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

    private data class Srv(
        val chat: ChatService,
        val pedidos: PedidoService,
    )

    private fun Application.testModule(): Srv {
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
        val chat = ChatService(notificaciones) { reloj }
        routing {
            authRoutes(auth)
            menuRoutes(menu)
            pedidoRoutes(pedidos, chat)
            empleadoRoutes(pedidos)
        }
        return Srv(chat, pedidos)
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

    private suspend fun ApplicationTestBuilder.crearPedido(token: String, productoId: Int = 1): PedidoDto {
        val req = CrearPedidoRequest(items = listOf(PedidoItemRequest(productoId, 1)))
        val res = client.post("/pedidos") {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(CrearPedidoRequest.serializer(), req))
        }
        assertEquals(HttpStatusCode.Created, res.status, res.bodyAsText())
        return json.decodeFromString(PedidoDto.serializer(), res.bodyAsText())
    }

    private fun avanzar(segundos: Long) {
        reloj = reloj.plus(segundos, DateTimeUnit.SECOND, TimeZone.UTC)
    }

    private suspend fun ApplicationTestBuilder.enviarMensaje(
        token: String,
        pedidoId: Int,
        texto: String,
    ): HttpResponse {
        avanzar(2)
        return client.post("/pedidos/$pedidoId/mensajes") {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(CrearMensajeRequest.serializer(), CrearMensajeRequest(texto)))
        }
    }

    private suspend fun ApplicationTestBuilder.leerMensajes(
        token: String,
        pedidoId: Int,
        desde: Int? = null,
    ): List<MensajePedidoDto> {
        val res = client.get("/pedidos/$pedidoId/mensajes") {
            bearer(token)
            desde?.let { parameter("desde", it) }
        }
        assertEquals(HttpStatusCode.OK, res.status, res.bodyAsText())
        return json.decodeFromString(ListSerializer(MensajePedidoDto.serializer()), res.bodyAsText())
    }

    @Test
    fun `estudiante y empleado conversan y se notifica a la otra parte`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")
        val empleado = login("empleado@upt.edu.mx", "Empleado123!")
        val pedido = crearPedido(alumno.token)

        val envioAlumno = enviarMensaje(alumno.token, pedido.id, "Hola, ¿todo bien?")
        assertEquals(HttpStatusCode.Created, envioAlumno.status, envioAlumno.bodyAsText())
        val mensajeAlumno = json.decodeFromString(MensajePedidoDto.serializer(), envioAlumno.bodyAsText())
        assertEquals("Hola, ¿todo bien?", mensajeAlumno.texto)
        assertEquals(alumno.usuario.id, mensajeAlumno.emisorId)
        assertEquals(alumno.usuario.nombre, mensajeAlumno.nombreEmisor)

        val avisoAlumno = notificaciones.chats.last()
        assertFalse(avisoAlumno.remitenteEsEmpleado)
        assertEquals(pedido.id, avisoAlumno.pedidoId)
        assertEquals(alumno.usuario.id, avisoAlumno.usuarioIdPropietario)

        val vistosPorEmpleado = leerMensajes(empleado.token, pedido.id)
        assertEquals(1, vistosPorEmpleado.size)

        val envioEmpleado = enviarMensaje(empleado.token, pedido.id, "Todo listo, en 5 minutos.")
        assertEquals(HttpStatusCode.Created, envioEmpleado.status, envioEmpleado.bodyAsText())
        val mensajeEmpleado = json.decodeFromString(MensajePedidoDto.serializer(), envioEmpleado.bodyAsText())
        assertEquals("Cafetería", mensajeEmpleado.nombreEmisor)

        val avisoEmpleado = notificaciones.chats.last()
        assertTrue(avisoEmpleado.remitenteEsEmpleado)
        assertEquals(alumno.usuario.id, avisoEmpleado.usuarioIdPropietario)

        val conversacion = leerMensajes(alumno.token, pedido.id)
        assertEquals(2, conversacion.size)
        assertEquals("Cafetería", conversacion.last().nombreEmisor)
    }

    @Test
    fun `un tercero no puede leer ni escribir el chat`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")
        val otro = login("alumno2@upt.edu.mx", "Alumno123!")
        val pedido = crearPedido(alumno.token)

        val lectura = client.get("/pedidos/${pedido.id}/mensajes") { bearer(otro.token) }
        assertEquals(HttpStatusCode.Forbidden, lectura.status, lectura.bodyAsText())

        avanzar(2)
        val escritura = client.post("/pedidos/${pedido.id}/mensajes") {
            bearer(otro.token)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(CrearMensajeRequest.serializer(), CrearMensajeRequest("No debería")))
        }
        assertEquals(HttpStatusCode.Forbidden, escritura.status, escritura.bodyAsText())
    }

    @Test
    fun `valida texto vacio largo html y caracteres de control`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")
        val pedido = crearPedido(alumno.token)

        val vacio = enviarMensaje(alumno.token, pedido.id, "   ")
        assertEquals(HttpStatusCode.BadRequest, vacio.status, vacio.bodyAsText())
        assertEquals("EMPTY_MESSAGE", json.decodeFromString(ApiError.serializer(), vacio.bodyAsText()).codigo)

        val largo = enviarMensaje(alumno.token, pedido.id, "a".repeat(301))
        assertEquals(HttpStatusCode.BadRequest, largo.status, largo.bodyAsText())
        assertEquals("MESSAGE_TOO_LONG", json.decodeFromString(ApiError.serializer(), largo.bodyAsText()).codigo)

        val html = enviarMensaje(alumno.token, pedido.id, "<script>alert(1)</script>")
        assertEquals(HttpStatusCode.BadRequest, html.status, html.bodyAsText())
        assertEquals("INVALID_MESSAGE", json.decodeFromString(ApiError.serializer(), html.bodyAsText()).codigo)

        val control = enviarMensaje(alumno.token, pedido.id, "hola\u0000mundo")
        assertEquals(HttpStatusCode.BadRequest, control.status, control.bodyAsText())
        assertEquals("INVALID_MESSAGE", json.decodeFromString(ApiError.serializer(), control.bodyAsText()).codigo)
    }

    @Test
    fun `limita a un mensaje por segundo por usuario`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")
        val pedido = crearPedido(alumno.token)

        avanzar(2)
        val primero = client.post("/pedidos/${pedido.id}/mensajes") {
            bearer(alumno.token)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(CrearMensajeRequest.serializer(), CrearMensajeRequest("Primero")))
        }
        assertEquals(HttpStatusCode.Created, primero.status, primero.bodyAsText())

        val segundo = client.post("/pedidos/${pedido.id}/mensajes") {
            bearer(alumno.token)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(CrearMensajeRequest.serializer(), CrearMensajeRequest("Segundo")))
        }
        assertEquals(HttpStatusCode.TooManyRequests, segundo.status, segundo.bodyAsText())

        avanzar(2)
        val tercero = client.post("/pedidos/${pedido.id}/mensajes") {
            bearer(alumno.token)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(CrearMensajeRequest.serializer(), CrearMensajeRequest("Tercero")))
        }
        assertEquals(HttpStatusCode.Created, tercero.status, tercero.bodyAsText())
    }

    @Test
    fun `chat es solo lectura cuando el pedido ya no esta activo`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")
        val empleado = login("empleado@upt.edu.mx", "Empleado123!")
        val pedido = crearPedido(alumno.token)

        client.post("/pedidos/${pedido.id}/confirmar") { bearer(alumno.token) }
        suspend fun cambiar(estado: EstadoPedido) = client.patch("/empleado/pedidos/${pedido.id}/estado") {
            bearer(empleado.token)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(CambiarEstadoRequest.serializer(), CambiarEstadoRequest(estado)))
        }
        assertEquals(HttpStatusCode.OK, cambiar(EstadoPedido.LISTO).status)
        assertEquals(HttpStatusCode.OK, cambiar(EstadoPedido.ENTREGADO).status)

        val intento = enviarMensaje(alumno.token, pedido.id, "¿Sigue abierto?")
        assertEquals(HttpStatusCode.Conflict, intento.status, intento.bodyAsText())
        assertEquals("CHAT_CLOSED", json.decodeFromString(ApiError.serializer(), intento.bodyAsText()).codigo)

        // La lectura sigue permitida en pedidos entregados.
        assertEquals(0, leerMensajes(alumno.token, pedido.id).size)
    }

    @Test
    fun `el contador de no leidos se calcula y se limpia al abrir el chat`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")
        val empleado = login("empleado@upt.edu.mx", "Empleado123!")
        val pedido = crearPedido(alumno.token)

        enviarMensaje(empleado.token, pedido.id, "Tu pedido va en camino")

        val pedidosAntes = json.decodeFromString(
            ListSerializer(PedidoDto.serializer()),
            client.get("/pedidos") { bearer(alumno.token) }.bodyAsText(),
        )
        assertEquals(1, pedidosAntes.single { it.id == pedido.id }.mensajesNoLeidos)

        leerMensajes(alumno.token, pedido.id)

        val pedidosDespues = json.decodeFromString(
            ListSerializer(PedidoDto.serializer()),
            client.get("/pedidos") { bearer(alumno.token) }.bodyAsText(),
        )
        assertEquals(0, pedidosDespues.single { it.id == pedido.id }.mensajesNoLeidos)

        // El estudiante responde y el empleado ve el contador en su lista.
        enviarMensaje(alumno.token, pedido.id, "Gracias")

        val listaEmpleado = json.decodeFromString(
            ListSerializer(PedidoDto.serializer()),
            client.get("/empleado/pedidos") { bearer(empleado.token) }.bodyAsText(),
        )
        assertEquals(1, listaEmpleado.single { it.id == pedido.id }.mensajesNoLeidos)

        leerMensajes(empleado.token, pedido.id)

        val listaEmpleadoDespues = json.decodeFromString(
            ListSerializer(PedidoDto.serializer()),
            client.get("/empleado/pedidos") { bearer(empleado.token) }.bodyAsText(),
        )
        assertEquals(0, listaEmpleadoDespues.single { it.id == pedido.id }.mensajesNoLeidos)
    }

    @Test
    fun `desde devuelve solo los mensajes nuevos`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")
        val pedido = crearPedido(alumno.token)

        val primero = json.decodeFromString(
            MensajePedidoDto.serializer(),
            enviarMensaje(alumno.token, pedido.id, "Primero").bodyAsText(),
        )
        val segundo = json.decodeFromString(
            MensajePedidoDto.serializer(),
            enviarMensaje(alumno.token, pedido.id, "Segundo").bodyAsText(),
        )

        val nuevos = leerMensajes(alumno.token, pedido.id, desde = primero.id)
        assertEquals(listOf(segundo.id), nuevos.map { it.id })
    }
}
