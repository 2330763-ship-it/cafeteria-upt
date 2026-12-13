package comedorapp.server

import comedorapp.server.auth.ApiException
import comedorapp.server.auth.JwtConfig
import comedorapp.server.config.AppConfig
import comedorapp.server.db.DatabaseFactory
import comedorapp.server.db.DatabaseFactory.dbQuery
import comedorapp.server.db.SeedData
import comedorapp.server.db.tables.LlegadasTable
import comedorapp.server.routes.authRoutes
import comedorapp.server.routes.configRoutes
import comedorapp.server.routes.empleadoRoutes
import comedorapp.server.routes.menuRoutes
import comedorapp.server.routes.pedidoRoutes
import comedorapp.server.services.AuthService
import comedorapp.server.services.MenuService
import comedorapp.server.services.PedidoService
import comedorapp.server.services.ReputacionService
import comedorapp.shared.ApiError
import comedorapp.shared.AuthResponse
import comedorapp.shared.ConfigCafeteriaDto
import comedorapp.shared.CrearPedidoRequest
import comedorapp.shared.EstadoPedido
import comedorapp.shared.LlegadaRequest
import comedorapp.shared.LoginRequest
import comedorapp.shared.PedidoDto
import comedorapp.shared.PedidoItemRequest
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
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import java.util.UUID
import kotlin.test.*

class LlegadaIntegrationTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun testConfig() = AppConfig(
        jwtSecret = "test-secret-very-long-for-jwt-1234567890",
        jwtIssuer = "comedorapp-test",
        jwtAudience = "comedorapp-app",
        jwtRealm = "comedorapp",
        confirmacionMinutos = 5,
        limiteRecogidaMinutos = 30,
        cafeteriaLat = 20.0833,
        cafeteriaLng = -98.3667,
        cafeteriaRadiusMeters = 150.0,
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

    private fun Application.testModule(config: AppConfig = testConfig()) {
        val jwtConfig = JwtConfig(config)
        install(ContentNegotiation) { json(json) }
        install(StatusPages) {
            exception<ApiException> { call, cause ->
                call.respondText(
                    json.encodeToString(ApiError.serializer(), ApiError(error = cause.message, codigo = cause.codigo ?: "ERROR")),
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
        val reputacion = ReputacionService()
        val auth = AuthService(jwtConfig)
        val menu = MenuService()
        val pedidos = PedidoService(config, reputacion)
        routing {
            authRoutes(auth)
            menuRoutes(menu)
            configRoutes(config)
            pedidoRoutes(pedidos)
            empleadoRoutes(pedidos)
        }
    }

    private suspend fun ApplicationTestBuilder.login(correo: String, password: String): AuthResponse {
        val res = client.post("/auth/login") {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(LoginRequest.serializer(), LoginRequest(correo, password)))
        }
        assertEquals(HttpStatusCode.OK, res.status, res.bodyAsText())
        return json.decodeFromString(AuthResponse.serializer(), res.bodyAsText())
    }

    private fun HttpRequestBuilder.bearer(token: String) {
        header(HttpHeaders.Authorization, "Bearer $token")
    }

    private suspend fun ApplicationTestBuilder.crearPedido(token: String): PedidoDto {
        val req = CrearPedidoRequest(items = listOf(PedidoItemRequest(productoId = 1, cantidad = 1)))
        val res = client.post("/pedidos") {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(CrearPedidoRequest.serializer(), req))
        }
        assertEquals(HttpStatusCode.Created, res.status, res.bodyAsText())
        return json.decodeFromString(PedidoDto.serializer(), res.bodyAsText())
    }

    private suspend fun ApplicationTestBuilder.pedidoEnPreparacion(token: String): PedidoDto {
        val pedido = crearPedido(token)
        val confirmado = client.post("/pedidos/${pedido.id}/confirmar") { bearer(token) }
        assertEquals(HttpStatusCode.OK, confirmado.status, confirmado.bodyAsText())
        return json.decodeFromString(PedidoDto.serializer(), confirmado.bodyAsText())
    }

    private suspend fun ApplicationTestBuilder.marcarLlegue(
        token: String,
        pedidoId: Int,
        latitud: Double,
        longitud: Double,
    ): HttpResponse = client.post("/pedidos/$pedidoId/llegue") {
        bearer(token)
        contentType(ContentType.Application.Json)
        setBody(json.encodeToString(LlegadaRequest.serializer(), LlegadaRequest(latitud, longitud)))
    }

    @Test
    fun `config cafeteria es publica`() = testApplication {
        setupDb()
        application { testModule() }
        val res = client.get("/config/cafeteria")
        assertEquals(HttpStatusCode.OK, res.status, res.bodyAsText())
        val config = json.decodeFromString(ConfigCafeteriaDto.serializer(), res.bodyAsText())
        assertEquals(20.0833, config.latitud)
        assertEquals(-98.3667, config.longitud)
        assertEquals(150.0, config.radioMetros)
    }

    @Test
    fun `llegada dentro del radio se registra y es idempotente`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")
        val pedido = pedidoEnPreparacion(alumno.token)

        val res = marcarLlegue(alumno.token, pedido.id, 20.0833, -98.3667)
        assertEquals(HttpStatusCode.OK, res.status, res.bodyAsText())
        val actualizado = json.decodeFromString(PedidoDto.serializer(), res.bodyAsText())
        assertNotNull(actualizado.llegada)
        assertTrue(actualizado.llegada!!.distanciaMetros < 1.0)
        assertTrue(actualizado.llegada!!.fecha!!.endsWith("Z"))

        // Un segundo aviso no duplica la llegada.
        val repetido = marcarLlegue(alumno.token, pedido.id, 20.0833, -98.3667)
        assertEquals(HttpStatusCode.OK, repetido.status, repetido.bodyAsText())
        val filas = transaction {
            LlegadasTable.selectAll().where { LlegadasTable.pedidoId eq pedido.id }.count()
        }
        assertEquals(1L, filas)
    }

    @Test
    fun `llegada fuera del radio responde 422 con la distancia`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")
        val pedido = pedidoEnPreparacion(alumno.token)

        val res = marcarLlegue(alumno.token, pedido.id, 20.0933, -98.3667)
        assertEquals(HttpStatusCode.UnprocessableEntity, res.status, res.bodyAsText())
        val error = json.decodeFromString(ApiError.serializer(), res.bodyAsText())
        assertEquals("FUERA_DE_RANGO", error.codigo)
        assertTrue(error.error.contains("Aún estás a"), error.error)
        assertTrue(error.error.contains("cafetería"), error.error)
    }

    @Test
    fun `llegada en estado invalido responde 409`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")
        val pedido = crearPedido(alumno.token)
        assertEquals(EstadoPedido.PENDIENTE_CONFIRMACION, pedido.estado)

        val res = marcarLlegue(alumno.token, pedido.id, 20.0833, -98.3667)
        assertEquals(HttpStatusCode.Conflict, res.status, res.bodyAsText())
        val error = json.decodeFromString(ApiError.serializer(), res.bodyAsText())
        assertEquals("INVALID_STATE", error.codigo)
    }

    @Test
    fun `usuario ajeno al pedido responde 403`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")
        val otro = login("alumno2@upt.edu.mx", "Alumno123!")
        val pedido = pedidoEnPreparacion(alumno.token)

        val res = marcarLlegue(otro.token, pedido.id, 20.0833, -98.3667)
        assertEquals(HttpStatusCode.Forbidden, res.status, res.bodyAsText())
    }

    @Test
    fun `coordenadas invalidas responden 400`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")
        val pedido = pedidoEnPreparacion(alumno.token)

        val res = marcarLlegue(alumno.token, pedido.id, 200.0, -98.3667)
        assertEquals(HttpStatusCode.BadRequest, res.status, res.bodyAsText())
    }
}
