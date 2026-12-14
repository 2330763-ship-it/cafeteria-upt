package comedorapp.server

import comedorapp.server.auth.ApiException
import comedorapp.server.auth.JwtConfig
import comedorapp.server.config.AppConfig
import comedorapp.server.db.DatabaseFactory
import comedorapp.server.db.SeedData
import comedorapp.server.routes.authRoutes
import comedorapp.server.routes.configurePanel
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
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.Database
import java.util.UUID
import kotlin.test.*

class PanelIntegrationTest {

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
        configurePanel()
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
        val res = client.post("/pedidos") {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(
                json.encodeToString(
                    CrearPedidoRequest.serializer(),
                    CrearPedidoRequest(items = listOf(PedidoItemRequest(productoId, 1))),
                ),
            )
        }
        assertEquals(HttpStatusCode.Created, res.status, res.bodyAsText())
        return json.decodeFromString(PedidoDto.serializer(), res.bodyAsText())
    }

    private suspend fun ApplicationTestBuilder.confirmar(token: String, pedidoId: Int) {
        val res = client.post("/pedidos/$pedidoId/confirmar") { bearer(token) }
        assertEquals(HttpStatusCode.OK, res.status, res.bodyAsText())
    }

    private suspend fun ApplicationTestBuilder.cambiarEstado(token: String, pedidoId: Int, estado: EstadoPedido) {
        val res = client.patch("/empleado/pedidos/$pedidoId/estado") {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(CambiarEstadoRequest.serializer(), CambiarEstadoRequest(estado)))
        }
        assertEquals(HttpStatusCode.OK, res.status, res.bodyAsText())
    }

    private suspend fun ApplicationTestBuilder.listarEmpleado(
        token: String,
        query: String = "",
    ): List<PedidoDto> {
        val res = client.get("/empleado/pedidos$query") { bearer(token) }
        assertEquals(HttpStatusCode.OK, res.status, res.bodyAsText())
        return json.decodeFromString(ListSerializer(PedidoDto.serializer()), res.bodyAsText())
    }

    @Test
    fun `panel sirve el index y los archivos con cabeceras de seguridad`() = testApplication {
        setupDb()
        application { testModule() }

        val index = client.get("/panel")
        assertEquals(HttpStatusCode.OK, index.status, index.bodyAsText())
        assertTrue(index.headers[HttpHeaders.ContentType]?.contains("text/html") == true)
        assertTrue(index.bodyAsText().contains("Panel de la cafetería"))
        assertTrue(index.bodyAsText().contains("js/app.js"))

        val csp = index.headers["Content-Security-Policy"].orEmpty()
        assertTrue(csp.contains("default-src 'self'"), csp)
        assertTrue(csp.contains("script-src 'self'"), csp)
        assertEquals("nosniff", index.headers["X-Content-Type-Options"])
        assertEquals("DENY", index.headers["X-Frame-Options"])

        val conBarra = client.get("/panel/")
        assertEquals(HttpStatusCode.OK, conBarra.status, conBarra.bodyAsText())

        val js = client.get("/panel/js/app.js")
        assertEquals(HttpStatusCode.OK, js.status, js.bodyAsText())
        assertTrue(js.headers[HttpHeaders.ContentType]?.contains("javascript") == true)
        assertTrue(js.headers["Content-Security-Policy"]?.contains("default-src 'self'") == true)

        val css = client.get("/panel/css/panel.css")
        assertEquals(HttpStatusCode.OK, css.status, css.bodyAsText())
        assertTrue(css.bodyAsText().contains("--primario"))
    }

    @Test
    fun `resumen exige token de empleado y devuelve los numeros del dia`() = testApplication {
        setupDb()
        application { testModule() }
        val sinToken = client.get("/empleado/pedidos/resumen")
        assertEquals(HttpStatusCode.Unauthorized, sinToken.status, sinToken.bodyAsText())

        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")
        val comoAlumno = client.get("/empleado/pedidos/resumen") { bearer(alumno.token) }
        assertEquals(HttpStatusCode.Forbidden, comoAlumno.status, comoAlumno.bodyAsText())

        val empleado = login("empleado@upt.edu.mx", "Empleado123!")
        val pedido = crearPedido(alumno.token)
        confirmar(alumno.token, pedido.id)
        cambiarEstado(empleado.token, pedido.id, EstadoPedido.LISTO)
        cambiarEstado(empleado.token, pedido.id, EstadoPedido.ENTREGADO)

        val res = client.get("/empleado/pedidos/resumen") { bearer(empleado.token) }
        assertEquals(HttpStatusCode.OK, res.status, res.bodyAsText())
        val resumen = json.decodeFromString(ResumenEmpleadoDto.serializer(), res.bodyAsText())

        val zona = TimeZone.of("America/Mexico_City")
        assertEquals(Clock.System.now().toLocalDateTime(zona).date.toString(), resumen.fecha)
        assertEquals(EstadoPedido.entries.map { it.name }.toSet(), resumen.porEstado.keys)
        assertEquals(1, resumen.entregados)
        assertEquals(pedido.total, resumen.totalEfectivo)
        assertNotNull(resumen.actualizadoEn)
        assertTrue(resumen.promedioConfirmacionAEntregaMinutos != null)
    }

    @Test
    fun `filtra pedidos por varios estados y por defecto devuelve todos`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")
        val empleado = login("empleado@upt.edu.mx", "Empleado123!")

        val pendiente = crearPedido(alumno.token)
        val enPreparacion = crearPedido(alumno.token)
        confirmar(alumno.token, enPreparacion.id)

        val dosEstados = listarEmpleado(
            empleado.token,
            "?estado=PENDIENTE_CONFIRMACION,EN_PREPARACION",
        )
        val ids = dosEstados.map { it.id }.toSet()
        assertTrue(pendiente.id in ids)
        assertTrue(enPreparacion.id in ids)
        assertTrue(dosEstados.all {
            it.estado == EstadoPedido.PENDIENTE_CONFIRMACION || it.estado == EstadoPedido.EN_PREPARACION
        })

        val repetido = listarEmpleado(empleado.token, "?estado=LISTO&estado=ENTREGADO")
        assertTrue(repetido.all {
            it.estado == EstadoPedido.LISTO || it.estado == EstadoPedido.ENTREGADO
        })

        val todos = listarEmpleado(empleado.token)
        assertTrue(todos.any { it.id == pendiente.id })
        assertTrue(todos.any { it.id == enPreparacion.id })

        val invalido = client.get("/empleado/pedidos?estado=NO_EXISTE") { bearer(empleado.token) }
        assertEquals(HttpStatusCode.BadRequest, invalido.status, invalido.bodyAsText())
    }

    @Test
    fun `detalle de empleado incluye articulos y nombre y rechaza estudiantes`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")
        val empleado = login("empleado@upt.edu.mx", "Empleado123!")
        val pedido = crearPedido(alumno.token)

        val ok = client.get("/empleado/pedidos/${pedido.id}") { bearer(empleado.token) }
        assertEquals(HttpStatusCode.OK, ok.status, ok.bodyAsText())
        val detalle = json.decodeFromString(PedidoDto.serializer(), ok.bodyAsText())
        assertEquals(pedido.id, detalle.id)
        assertFalse(detalle.nombreUsuario.isNullOrBlank())
        assertTrue(detalle.items.isNotEmpty())

        val comoAlumno = client.get("/empleado/pedidos/${pedido.id}") { bearer(alumno.token) }
        assertEquals(HttpStatusCode.Forbidden, comoAlumno.status, comoAlumno.bodyAsText())
    }

    private fun productoRequest(
        nombre: String = "Producto de prueba",
        precio: Double = 25.0,
        stock: Int = 10,
    ) = ProductoRequest(
        categoriaId = 1,
        nombre = nombre,
        descripcion = "Producto creado desde el panel",
        precio = precio,
        disponible = true,
        empaquetado = false,
        stock = stock,
        tiempoPreparacion = TiempoPreparacion.INMEDIATO,
    )

    @Test
    fun `solo empleados administran productos`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")
        val empleado = login("empleado@upt.edu.mx", "Empleado123!")

        val comoAlumno = client.post("/productos") {
            bearer(alumno.token)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(ProductoRequest.serializer(), productoRequest()))
        }
        assertEquals(HttpStatusCode.Forbidden, comoAlumno.status, comoAlumno.bodyAsText())

        val valido = client.post("/productos") {
            bearer(empleado.token)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(ProductoRequest.serializer(), productoRequest()))
        }
        assertEquals(HttpStatusCode.Created, valido.status, valido.bodyAsText())
        val creado = json.decodeFromString(ProductoDto.serializer(), valido.bodyAsText())

        val actualizado = client.put("/productos/${creado.id}") {
            bearer(empleado.token)
            contentType(ContentType.Application.Json)
            setBody(
                json.encodeToString(
                    ProductoRequest.serializer(),
                    productoRequest(nombre = "Producto actualizado", precio = 30.0),
                ),
            )
        }
        assertEquals(HttpStatusCode.OK, actualizado.status, actualizado.bodyAsText())
        assertEquals("Producto actualizado", json.decodeFromString(ProductoDto.serializer(), actualizado.bodyAsText()).nombre)

        val sinStock = client.patch("/productos/${creado.id}/stock") {
            bearer(empleado.token)
            contentType(ContentType.Application.Json)
            setBody("""{"stock":4}""")
        }
        assertEquals(HttpStatusCode.OK, sinStock.status, sinStock.bodyAsText())

        val noDisponible = client.patch("/productos/${creado.id}/disponibilidad") {
            bearer(empleado.token)
            contentType(ContentType.Application.Json)
            setBody("""{"disponible":false}""")
        }
        assertEquals(HttpStatusCode.OK, noDisponible.status, noDisponible.bodyAsText())
        assertFalse(json.decodeFromString(ProductoDto.serializer(), noDisponible.bodyAsText()).disponible)

        val borrado = client.delete("/productos/${creado.id}") { bearer(empleado.token) }
        assertEquals(HttpStatusCode.OK, borrado.status, borrado.bodyAsText())
    }

    @Test
    fun `valida productos y no borra los que ya estan en pedidos`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")
        val empleado = login("empleado@upt.edu.mx", "Empleado123!")

        val sinNombre = client.post("/productos") {
            bearer(empleado.token)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(ProductoRequest.serializer(), productoRequest(nombre = "  ")))
        }
        assertEquals(HttpStatusCode.BadRequest, sinNombre.status, sinNombre.bodyAsText())

        val precioNegativo = client.post("/productos") {
            bearer(empleado.token)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(ProductoRequest.serializer(), productoRequest(precio = -1.0)))
        }
        assertEquals(HttpStatusCode.BadRequest, precioNegativo.status, precioNegativo.bodyAsText())

        val stockNegativo = client.post("/productos") {
            bearer(empleado.token)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(ProductoRequest.serializer(), productoRequest(stock = -2)))
        }
        assertEquals(HttpStatusCode.BadRequest, stockNegativo.status, stockNegativo.bodyAsText())

        val stockInvalido = client.patch("/productos/1/stock") {
            bearer(empleado.token)
            contentType(ContentType.Application.Json)
            setBody("""{"stock":-5}""")
        }
        assertEquals(HttpStatusCode.BadRequest, stockInvalido.status, stockInvalido.bodyAsText())

        // Producto 1 aparece en el pedido creado: no debe poder eliminarse.
        crearPedido(alumno.token, productoId = 1)
        val enUso = client.delete("/productos/1") { bearer(empleado.token) }
        assertEquals(HttpStatusCode.Conflict, enUso.status, enUso.bodyAsText())
        assertEquals("PRODUCT_IN_USE", json.decodeFromString(ApiError.serializer(), enUso.bodyAsText()).codigo)
    }

    @Test
    fun `promociones exigen empleado y validan sus datos`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")
        val empleado = login("empleado@upt.edu.mx", "Empleado123!")

        val promo = PromocionRequest(
            titulo = "Combo del panel",
            descripcion = "Prueba",
            precioCombo = 35.0,
            vigenteHasta = "2026-12-31T23:59:59Z",
            activa = true,
            componentes = listOf(
                PromocionComponenteRequest(productoId = 9, cantidad = 1),
                PromocionComponenteRequest(productoId = 59, cantidad = 1),
            ),
        )
        val comoAlumno = client.post("/promociones") {
            bearer(alumno.token)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(PromocionRequest.serializer(), promo))
        }
        assertEquals(HttpStatusCode.Forbidden, comoAlumno.status, comoAlumno.bodyAsText())

        val sinTitulo = client.post("/promociones") {
            bearer(empleado.token)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(PromocionRequest.serializer(), promo.copy(titulo = " ")))
        }
        assertEquals(HttpStatusCode.BadRequest, sinTitulo.status, sinTitulo.bodyAsText())

        val precioNegativo = client.post("/promociones") {
            bearer(empleado.token)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(PromocionRequest.serializer(), promo.copy(precioCombo = -5.0)))
        }
        assertEquals(HttpStatusCode.BadRequest, precioNegativo.status, precioNegativo.bodyAsText())

        val precioMayorAlNormal = client.post("/promociones") {
            bearer(empleado.token)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(PromocionRequest.serializer(), promo.copy(precioCombo = 99.0)))
        }
        assertEquals(HttpStatusCode.BadRequest, precioMayorAlNormal.status, precioMayorAlNormal.bodyAsText())

        val creada = client.post("/promociones") {
            bearer(empleado.token)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(PromocionRequest.serializer(), promo))
        }
        assertEquals(HttpStatusCode.Created, creada.status, creada.bodyAsText())
        val promoDto = json.decodeFromString(PromocionDto.serializer(), creada.bodyAsText())

        val desactivada = client.put("/promociones/${promoDto.id}") {
            bearer(empleado.token)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(PromocionRequest.serializer(), promo.copy(activa = false)))
        }
        assertEquals(HttpStatusCode.OK, desactivada.status, desactivada.bodyAsText())
        assertFalse(json.decodeFromString(PromocionDto.serializer(), desactivada.bodyAsText()).activa)

        val borrada = client.delete("/promociones/${promoDto.id}") { bearer(empleado.token) }
        assertEquals(HttpStatusCode.OK, borrada.status, borrada.bodyAsText())
    }
}
