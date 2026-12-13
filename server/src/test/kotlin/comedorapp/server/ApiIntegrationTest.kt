package comedorapp.server

import comedorapp.server.auth.ApiException
import comedorapp.server.auth.JwtConfig
import comedorapp.server.config.AppConfig
import comedorapp.server.db.DatabaseFactory
import comedorapp.server.db.SeedData
import comedorapp.server.db.tables.DispositivosTable
import comedorapp.server.db.tables.IncumplimientosTable
import comedorapp.server.db.tables.PedidosTable
import comedorapp.server.db.tables.UsuariosTable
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
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import java.util.UUID
import kotlin.test.*

class ApiIntegrationTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun testConfig(confirmacionMin: Int = 5, limiteMin: Int = 30) = AppConfig(
        jwtSecret = "test-secret-very-long-for-jwt-1234567890",
        jwtIssuer = "comedorapp-test",
        jwtAudience = "comedorapp-app",
        jwtRealm = "comedorapp",
        confirmacionMinutos = confirmacionMin,
        limiteRecogidaMinutos = limiteMin,
    )

    private fun setupDb(): Database {
        val name = "test_${UUID.randomUUID().toString().replace("-", "")}"
        val db = Database.connect(
            url = "jdbc:h2:mem:$name;MODE=MYSQL;DB_CLOSE_DELAY=-1;",
            driver = "org.h2.Driver",
            user = "sa",
            password = ""
        )
        DatabaseFactory.initWithDatabase(db)
        SeedData.insertIfEmpty()
        return db
    }

    private fun Application.testModule(config: AppConfig = testConfig()): TestServices {
        val jwtConfig = JwtConfig(config)
        install(ContentNegotiation) { json(json) }
        install(StatusPages) {
            exception<ApiException> { call, cause ->
                call.respondText(json.encodeToString(ApiError.serializer(), ApiError(error = cause.message, codigo = cause.codigo ?: "ERROR")), ContentType.Application.Json, cause.status)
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
                    call.respondText(json.encodeToString(ApiError.serializer(), ApiError(error = "No autenticado", codigo = "UNAUTHORIZED")), ContentType.Application.Json, HttpStatusCode.Unauthorized)
                }
            }
        }
        val reputacionService = ReputacionService()
        val authService = AuthService(jwtConfig)
        val menuService = MenuService()
        val pedidoService = PedidoService(config, reputacionService)
        routing {
            get("/health") { call.respond(mapOf("status" to "healthy")) }
            authRoutes(authService)
            menuRoutes(menuService)
            pedidoRoutes(pedidoService)
            empleadoRoutes(pedidoService)
        }
        return TestServices(authService, menuService, pedidoService, reputacionService, config)
    }

    data class TestServices(
        val auth: AuthService,
        val menu: MenuService,
        val pedidos: PedidoService,
        val reputacion: ReputacionService,
        val config: AppConfig,
    )

    private suspend fun HttpResponse.bodyText(): String = bodyAsText()

    private suspend fun ApplicationTestBuilder.login(correo: String, password: String): AuthResponse {
        val res = client.post("/auth/login") {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(LoginRequest.serializer(), LoginRequest(correo, password)))
        }
        assertEquals(HttpStatusCode.OK, res.status, "Login falló: ${res.bodyText()}")
        return json.decodeFromString(AuthResponse.serializer(), res.bodyText())
    }

    private fun HttpRequestBuilder.bearer(token: String) {
        header(HttpHeaders.Authorization, "Bearer $token")
    }

    // ---------- SALUD ----------

    @Test
    fun `health responde 200 sin autenticacion`() = testApplication {
        setupDb()
        application { testModule() }
        val res = client.get("/health")
        assertEquals(HttpStatusCode.OK, res.status)
        assertTrue(res.bodyText().contains("healthy"))
    }

    // ---------- AUTH ----------

    @Test
    fun `registro login y me funcionan`() = testApplication {
        setupDb()
        application { testModule() }

        val correo = "nuevo${UUID.randomUUID().toString().take(8)}@upt.edu.mx"
        val regRes = client.post("/auth/registro") {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(RegistroRequest.serializer(), RegistroRequest("Nuevo Alumno", correo, "Password123!")))
        }
        assertEquals(HttpStatusCode.Created, regRes.status, regRes.bodyText())
        val auth = json.decodeFromString(AuthResponse.serializer(), regRes.bodyText())
        assertEquals(correo, auth.usuario.correo)
        assertEquals(Rol.ESTUDIANTE, auth.usuario.rol)
        assertTrue(auth.token.isNotBlank())

        val meRes = client.get("/me") { bearer(auth.token) }
        assertEquals(HttpStatusCode.OK, meRes.status)
        val me = json.decodeFromString(UsuarioDto.serializer(), meRes.bodyText())
        assertEquals(auth.usuario.id, me.id)

        val badLogin = client.post("/auth/login") {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(LoginRequest.serializer(), LoginRequest(correo, "mala")))
        }
        assertEquals(HttpStatusCode.Unauthorized, badLogin.status)
    }

    @Test
    fun `me sin token responde 401`() = testApplication {
        setupDb()
        application { testModule() }
        val res = client.get("/me")
        assertEquals(HttpStatusCode.Unauthorized, res.status)
    }

    @Test
    fun `registro duplica correo da 409`() = testApplication {
        setupDb()
        application { testModule() }
        val body = json.encodeToString(RegistroRequest.serializer(), RegistroRequest("X", "alumno1@upt.edu.mx", "Password123!"))
        val res = client.post("/auth/registro") { contentType(ContentType.Application.Json); setBody(body) }
        assertEquals(HttpStatusCode.Conflict, res.status)
    }

    @Test
    fun `registrar dispositivo requiere auth`() = testApplication {
        setupDb()
        application { testModule() }
        val login = login("alumno1@upt.edu.mx", "Alumno123!")
        val res = client.post("/dispositivos") {
            bearer(login.token)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(RegistrarDispositivoRequest.serializer(), RegistrarDispositivoRequest("token-fcm-123", "ANDROID")))
        }
        assertEquals(HttpStatusCode.Created, res.status)
    }

    @Test
    fun `registrar el mismo token lo reasigna al usuario actual`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno1 = login("alumno1@upt.edu.mx", "Alumno123!")
        val alumno2 = login("alumno2@upt.edu.mx", "Alumno123!")
        val token = "token-compartido"

        suspend fun registrar(auth: AuthResponse) = client.post("/dispositivos") {
            bearer(auth.token)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(RegistrarDispositivoRequest.serializer(), RegistrarDispositivoRequest(token, "ANDROID")))
        }

        assertEquals(HttpStatusCode.Created, registrar(alumno1).status)
        assertEquals(HttpStatusCode.Created, registrar(alumno2).status)

        val filas = transaction {
            DispositivosTable.selectAll().where { DispositivosTable.tokenFcm eq token }.map {
                it[DispositivosTable.usuarioId]
            }
        }
        assertEquals(listOf(alumno2.usuario.id), filas)
    }

    @Test
    fun `eliminar dispositivo borra el token del usuario`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")
        val token = "token-a-eliminar"

        client.post("/dispositivos") {
            bearer(alumno.token)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(RegistrarDispositivoRequest.serializer(), RegistrarDispositivoRequest(token, "ANDROID")))
        }

        val sinToken = client.delete("/dispositivos") { bearer(alumno.token) }
        assertEquals(HttpStatusCode.BadRequest, sinToken.status)

        val borrar = client.delete("/dispositivos?token=$token") { bearer(alumno.token) }
        assertEquals(HttpStatusCode.OK, borrar.status, borrar.bodyText())

        val restantes = transaction {
            DispositivosTable.selectAll().where { DispositivosTable.tokenFcm eq token }.count()
        }
        assertEquals(0L, restantes)
    }

    @Test
    fun `notificacion de prueba sin servicio responde 503`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")
        val res = client.post("/dispositivos/prueba") { bearer(alumno.token) }
        assertEquals(HttpStatusCode.ServiceUnavailable, res.status)
    }
}
