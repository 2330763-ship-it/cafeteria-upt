package comedorapp.server

import comedorapp.server.auth.ApiException
import comedorapp.server.auth.JwtConfig
import comedorapp.server.auth.LoginRateLimiter
import comedorapp.server.config.AppConfig
import comedorapp.server.config.Entorno
import comedorapp.server.db.DatabaseFactory
import comedorapp.server.db.SeedData
import comedorapp.server.routes.authRoutes
import comedorapp.server.services.AuthService
import comedorapp.shared.ApiError
import comedorapp.shared.AuthResponse
import comedorapp.shared.LoginRequest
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
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.Database
import java.util.UUID
import kotlin.test.*

class SecurityIntegrationTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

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

    private fun Application.testModule(limiter: LoginRateLimiter = LoginRateLimiter()) {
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
        configureCors()
        val auth = AuthService(jwtConfig)
        routing { authRoutes(auth, null, limiter) }
    }

    private suspend fun ApplicationTestBuilder.login(
        correo: String,
        password: String,
    ): HttpResponse = client.post("/auth/login") {
        contentType(ContentType.Application.Json)
        setBody(json.encodeToString(LoginRequest.serializer(), LoginRequest(correo, password)))
    }

    @Test
    fun `las contrasenas demo se actualizan desde variables de forma idempotente`() {
        setupDb()

        val primera = SeedData.actualizarPasswordsDeDemo("EmpleadoNuevo123", "EstudianteNuevo123")
        assertEquals(7, primera, "2 empleados + 5 estudiantes del seed")

        val segunda = SeedData.actualizarPasswordsDeDemo("EmpleadoNuevo123", "EstudianteNuevo123")
        assertEquals(0, segunda, "Aplicar de nuevo no debe cambiar hashes ya válidos")

        val soloEmpleado = SeedData.actualizarPasswordsDeDemo("OtraEmpleado123", null)
        assertEquals(2, soloEmpleado)
        assertEquals(0, SeedData.actualizarPasswordsDeDemo(null, null))
    }

    @Test
    fun `el login usa las contrasenas actualizadas sin romper el flujo normal`() = testApplication {
        setupDb()
        application { testModule() }
        SeedData.actualizarPasswordsDeDemo("EmpleadoNuevo123", "EstudianteNuevo123")

        val empleado = login("empleado@upt.edu.mx", "EmpleadoNuevo123")
        assertEquals(HttpStatusCode.OK, empleado.status, empleado.bodyAsText())
        assertEquals(
            "EMPLEADO",
            json.decodeFromString(AuthResponse.serializer(), empleado.bodyAsText()).usuario.rol.name,
        )

        val alumno = login("alumno1@upt.edu.mx", "EstudianteNuevo123")
        assertEquals(HttpStatusCode.OK, alumno.status, alumno.bodyAsText())

        // La contraseña anterior del seed deja de ser válida.
        val anterior = login("alumno1@upt.edu.mx", "Alumno123!")
        assertEquals(HttpStatusCode.Unauthorized, anterior.status, anterior.bodyAsText())
    }

    @Test
    fun `DB_RESET se rechaza en produccion o con RAILWAY_ENVIRONMENT`() {
        assertTrue(Entorno.dbResetPermitido(true, appEnv = "development", railwayEnvironment = null))
        assertFalse(Entorno.dbResetPermitido(true, appEnv = "production", railwayEnvironment = null))
        assertFalse(Entorno.dbResetPermitido(true, appEnv = null, railwayEnvironment = "production"))
        assertFalse(Entorno.dbResetPermitido(true, appEnv = "production", railwayEnvironment = "production"))
        assertTrue(Entorno.dbResetPermitido(false, appEnv = "production", railwayEnvironment = "production"))
        assertTrue(Entorno.esProduccion("PRODUCTION", null))
        assertFalse(Entorno.esProduccion("development", ""))
    }

    @Test
    fun `bloquea tras cinco intentos fallidos e incluye el limite por IP`() = testApplication {
        setupDb()
        var reloj: Instant = Clock.System.now()
        val limiter = LoginRateLimiter(clock = { reloj })
        application { testModule(limiter) }

        repeat(5) { intento ->
            val res = login("empleado@upt.edu.mx", "ClaveIncorrecta$intento")
            assertEquals(HttpStatusCode.Unauthorized, res.status, "Intento $intento: ${res.bodyAsText()}")
        }

        val bloqueada = login("empleado@upt.edu.mx", "Empleado123!")
        assertEquals(HttpStatusCode.TooManyRequests, bloqueada.status, bloqueada.bodyAsText())
        assertEquals(
            "LOGIN_RATE_LIMIT",
            json.decodeFromString(ApiError.serializer(), bloqueada.bodyAsText()).codigo,
        )

        // El límite por IP también cubre otros correos desde el mismo cliente.
        val otraCuenta = login("alumno1@upt.edu.mx", "Alumno123!")
        assertEquals(HttpStatusCode.TooManyRequests, otraCuenta.status, otraCuenta.bodyAsText())

        reloj = reloj.plus(61, DateTimeUnit.SECOND, TimeZone.UTC)
        val despues = login("empleado@upt.edu.mx", "Empleado123!")
        assertEquals(HttpStatusCode.OK, despues.status, despues.bodyAsText())
    }

    @Test
    fun `un login correcto no consume intentos`() = testApplication {
        setupDb()
        application { testModule() }

        repeat(10) {
            val res = login("empleado@upt.edu.mx", "Empleado123!")
            assertEquals(HttpStatusCode.OK, res.status, res.bodyAsText())
        }
    }

    @Test
    fun `CORS no abre origenes arbitrarios`() = testApplication {
        setupDb()
        application { testModule() }

        val preflight = client.options("/auth/login") {
            header(HttpHeaders.Origin, "https://sitio-malicioso.example")
            header(HttpHeaders.AccessControlRequestMethod, "POST")
        }
        assertNull(preflight.headers[HttpHeaders.AccessControlAllowOrigin])

        val simple = client.get("/health") {
            header(HttpHeaders.Origin, "https://sitio-malicioso.example")
        }
        assertNull(simple.headers[HttpHeaders.AccessControlAllowOrigin])
    }
}
