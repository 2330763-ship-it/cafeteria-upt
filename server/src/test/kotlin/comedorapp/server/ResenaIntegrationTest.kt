package comedorapp.server

import comedorapp.server.auth.ApiException
import comedorapp.server.auth.JwtConfig
import comedorapp.server.config.AppConfig
import comedorapp.server.db.DatabaseFactory
import comedorapp.server.db.SeedData
import comedorapp.server.routes.authRoutes
import comedorapp.server.routes.empleadoRoutes
import comedorapp.server.routes.menuRoutes
import comedorapp.server.routes.pedidoRoutes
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
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.Database
import java.util.UUID
import kotlin.test.*

class ResenaIntegrationTest {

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

    private fun Application.testModule() {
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
        routing {
            authRoutes(auth)
            menuRoutes(menu)
            pedidoRoutes(pedidos)
            empleadoRoutes(pedidos)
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

    private suspend fun ApplicationTestBuilder.cambiarEstado(
        tokenEmpleado: String,
        pedidoId: Int,
        estado: EstadoPedido,
    ) {
        val res = client.patch("/empleado/pedidos/$pedidoId/estado") {
            bearer(tokenEmpleado)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(CambiarEstadoRequest.serializer(), CambiarEstadoRequest(estado)))
        }
        assertEquals(HttpStatusCode.OK, res.status, res.bodyAsText())
    }

    /** Crea, confirma y entrega un pedido con el producto indicado. */
    private suspend fun ApplicationTestBuilder.entregarPedido(
        tokenAlumno: String,
        tokenEmpleado: String,
        productoId: Int = 1,
    ): PedidoDto {
        val pedido = crearPedido(tokenAlumno, productoId)
        val confirmar = client.post("/pedidos/${pedido.id}/confirmar") { bearer(tokenAlumno) }
        assertEquals(HttpStatusCode.OK, confirmar.status, confirmar.bodyAsText())
        cambiarEstado(tokenEmpleado, pedido.id, EstadoPedido.LISTO)
        cambiarEstado(tokenEmpleado, pedido.id, EstadoPedido.ENTREGADO)
        return pedido
    }

    private suspend fun ApplicationTestBuilder.leerResenas(
        token: String,
        productoId: Int = 1,
    ): ResenasProductoDto {
        val res = client.get("/productos/$productoId/resenas") { bearer(token) }
        assertEquals(HttpStatusCode.OK, res.status, res.bodyAsText())
        return json.decodeFromString(ResenasProductoDto.serializer(), res.bodyAsText())
    }

    private suspend fun ApplicationTestBuilder.publicarResena(
        token: String,
        calificacion: Int,
        comentario: String = "",
        productoId: Int = 1,
    ): HttpResponse = client.post("/productos/$productoId/resenas") {
        bearer(token)
        contentType(ContentType.Application.Json)
        setBody(
            json.encodeToString(
                CrearResenaRequest.serializer(),
                CrearResenaRequest(calificacion = calificacion, comentario = comentario),
            ),
        )
    }

    @Test
    fun `solo se puede resenar despues de un pedido entregado`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")
        val empleado = login("empleado@upt.edu.mx", "Empleado123!")

        val sinPedido = leerResenas(alumno.token)
        assertEquals(0, sinPedido.total)
        assertEquals(0.0, sinPedido.promedio)
        assertFalse(sinPedido.puedeResenar)
        assertTrue(sinPedido.resenas.isEmpty())

        val intento = publicarResena(alumno.token, 5, "Muy rico")
        assertEquals(HttpStatusCode.Forbidden, intento.status, intento.bodyAsText())
        assertEquals("REVIEW_NOT_ALLOWED", json.decodeFromString(ApiError.serializer(), intento.bodyAsText()).codigo)

        entregarPedido(alumno.token, empleado.token)

        val habilitado = leerResenas(alumno.token)
        assertTrue(habilitado.puedeResenar)

        val publicada = publicarResena(alumno.token, 5, "Muy rico")
        assertEquals(HttpStatusCode.Created, publicada.status, publicada.bodyAsText())
        val resumen = json.decodeFromString(ResenasProductoDto.serializer(), publicada.bodyAsText())
        assertEquals(1, resumen.total)
        assertEquals(5.0, resumen.promedio)
        assertEquals("Muy rico", resumen.resenas.single().comentario)
        assertEquals(alumno.usuario.id, resumen.miResena?.usuarioId)
    }

    @Test
    fun `una resena por usuario y producto se actualiza`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")
        val empleado = login("empleado@upt.edu.mx", "Empleado123!")
        entregarPedido(alumno.token, empleado.token)

        assertEquals(HttpStatusCode.Created, publicarResena(alumno.token, 5, "Primera").status)
        val segunda = publicarResena(alumno.token, 2, "Cambié de opinión")
        assertEquals(HttpStatusCode.Created, segunda.status, segunda.bodyAsText())

        val resumen = json.decodeFromString(ResenasProductoDto.serializer(), segunda.bodyAsText())
        assertEquals(1, resumen.total, "No debe crear una segunda reseña del mismo usuario")
        assertEquals(2.0, resumen.promedio)
        assertEquals("Cambié de opinión", resumen.resenas.single().comentario)
    }

    @Test
    fun `el promedio y el total se calculan con las resenas de todos`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno1 = login("alumno1@upt.edu.mx", "Alumno123!")
        val alumno2 = login("alumno2@upt.edu.mx", "Alumno123!")
        val empleado = login("empleado@upt.edu.mx", "Empleado123!")

        entregarPedido(alumno1.token, empleado.token)
        entregarPedido(alumno2.token, empleado.token)

        assertEquals(HttpStatusCode.Created, publicarResena(alumno1.token, 5, "Excelente").status)
        assertEquals(HttpStatusCode.Created, publicarResena(alumno2.token, 3, "Está bien").status)

        val resumen = leerResenas(alumno1.token)
        assertEquals(2, resumen.total)
        assertEquals(4.0, resumen.promedio)

        // El autor se muestra abreviado en la lista pública de reseñas.
        assertTrue(resumen.resenas.all { it.nombreUsuario?.contains(".") == true }, resumen.resenas.toString())
        assertTrue(resumen.resenas.none { it.nombreUsuario == "Ana García" })
    }

    @Test
    fun `valida calificacion y longitud del comentario`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")
        val empleado = login("empleado@upt.edu.mx", "Empleado123!")
        entregarPedido(alumno.token, empleado.token)

        val cero = publicarResena(alumno.token, 0)
        assertEquals(HttpStatusCode.BadRequest, cero.status, cero.bodyAsText())
        assertEquals("INVALID_RATING", json.decodeFromString(ApiError.serializer(), cero.bodyAsText()).codigo)

        val seis = publicarResena(alumno.token, 6)
        assertEquals(HttpStatusCode.BadRequest, seis.status, seis.bodyAsText())
        assertEquals("INVALID_RATING", json.decodeFromString(ApiError.serializer(), seis.bodyAsText()).codigo)

        val largo = publicarResena(alumno.token, 4, "a".repeat(301))
        assertEquals(HttpStatusCode.BadRequest, largo.status, largo.bodyAsText())
        assertEquals("COMMENT_TOO_LONG", json.decodeFromString(ApiError.serializer(), largo.bodyAsText()).codigo)

        val limite = publicarResena(alumno.token, 4, "a".repeat(300))
        assertEquals(HttpStatusCode.Created, limite.status, limite.bodyAsText())
    }

    @Test
    fun `solo resena productos incluidos en el pedido entregado`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")
        val empleado = login("empleado@upt.edu.mx", "Empleado123!")
        entregarPedido(alumno.token, empleado.token, productoId = 1)

        val otroProducto = publicarResena(alumno.token, 5, "No lo pedí", productoId = 2)
        assertEquals(HttpStatusCode.Forbidden, otroProducto.status, otroProducto.bodyAsText())
        assertEquals("REVIEW_NOT_ALLOWED", json.decodeFromString(ApiError.serializer(), otroProducto.bodyAsText()).codigo)
    }

    @Test
    fun `requiere autenticacion para consultar y publicar`() = testApplication {
        setupDb()
        application { testModule() }

        val lectura = client.get("/productos/1/resenas")
        assertEquals(HttpStatusCode.Unauthorized, lectura.status, lectura.bodyAsText())

        val escritura = client.post("/productos/1/resenas") {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(CrearResenaRequest.serializer(), CrearResenaRequest(5, "Hola")))
        }
        assertEquals(HttpStatusCode.Unauthorized, escritura.status, escritura.bodyAsText())
    }
}
