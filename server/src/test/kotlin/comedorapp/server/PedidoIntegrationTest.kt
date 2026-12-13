package comedorapp.server

import comedorapp.server.auth.ApiException
import comedorapp.server.auth.JwtConfig
import comedorapp.server.config.AppConfig
import comedorapp.server.db.DatabaseFactory
import comedorapp.server.db.SeedData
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
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import java.util.UUID
import kotlin.test.*

class PedidoIntegrationTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun testConfig(confirmacionMin: Int = 5, limiteMin: Int = 30) = AppConfig(
        jwtSecret = "test-secret-very-long-for-jwt-1234567890",
        jwtIssuer = "comedorapp-test",
        jwtAudience = "comedorapp-app",
        jwtRealm = "comedorapp",
        confirmacionMinutos = confirmacionMin,
        limiteRecogidaMinutos = limiteMin,
    )

    private fun setupDb() {
        val name = "test_${UUID.randomUUID().toString().replace("-", "")}"
        val db = Database.connect(
            url = "jdbc:h2:mem:$name;MODE=MYSQL;DB_CLOSE_DELAY=-1;",
            driver = "org.h2.Driver",
            user = "sa",
            password = ""
        )
        DatabaseFactory.initWithDatabase(db)
        SeedData.insertIfEmpty()
    }

    private data class Srv(
        val config: AppConfig,
        val auth: AuthService,
        val menu: MenuService,
        val pedidos: PedidoService,
        val reputacion: ReputacionService,
    )

    private fun Application.testModule(config: AppConfig = testConfig()): Srv {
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
        val reputacion = ReputacionService()
        val auth = AuthService(jwtConfig)
        val menu = MenuService()
        val pedidos = PedidoService(config, reputacion)
        routing {
            authRoutes(auth)
            menuRoutes(menu)
            pedidoRoutes(pedidos)
            empleadoRoutes(pedidos)
        }
        return Srv(config, auth, menu, pedidos, reputacion)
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

    private suspend fun ApplicationTestBuilder.crearPedido(token: String, productoId: Int, cantidad: Int = 1): PedidoDto {
        val req = CrearPedidoRequest(items = listOf(PedidoItemRequest(productoId, cantidad)))
        val res = client.post("/pedidos") {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(CrearPedidoRequest.serializer(), req))
        }
        assertEquals(HttpStatusCode.Created, res.status, res.bodyAsText())
        return json.decodeFromString(PedidoDto.serializer(), res.bodyAsText())
    }

    @Test
    fun `menu lista categorias productos y promociones`() = testApplication {
        setupDb()
        application { testModule() }

        val cats = client.get("/categorias")
        assertEquals(HttpStatusCode.OK, cats.status)
        val categorias = json.decodeFromString(ListSerializer(CategoriaDto.serializer()), cats.bodyAsText())
        assertEquals(10, categorias.size)

        val prods = client.get("/productos?categoria=${categorias.first().id}")
        assertEquals(HttpStatusCode.OK, prods.status)
        val productos = json.decodeFromString(ListSerializer(ProductoDto.serializer()), prods.bodyAsText())
        assertTrue(productos.isNotEmpty())
        assertTrue(productos.all { it.categoriaId == categorias.first().id })

        val promos = client.get("/promociones")
        assertEquals(HttpStatusCode.OK, promos.status)
        val promociones = json.decodeFromString(ListSerializer(PromocionDto.serializer()), promos.bodyAsText())
        assertTrue(promociones.size >= 2)
    }

    @Test
    fun `empleado puede crear y actualizar producto`() = testApplication {
        setupDb()
        application { testModule() }
        val emp = login("empleado@upt.edu.mx", "Empleado123!")

        val crear = client.post("/productos") {
            bearer(emp.token)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(ProductoRequest.serializer(), ProductoRequest(
                categoriaId = 1, nombre = "Torta de prueba", descripcion = "desc", precio = 55.0, stock = 10
            )))
        }
        assertEquals(HttpStatusCode.Created, crear.status, crear.bodyAsText())
        val creado = json.decodeFromString(ProductoDto.serializer(), crear.bodyAsText())

        val stockRes = client.patch("/productos/${creado.id}/stock") {
            bearer(emp.token)
            contentType(ContentType.Application.Json)
            setBody("""{"stock": 99}""")
        }
        assertEquals(HttpStatusCode.OK, stockRes.status, stockRes.bodyAsText())
        val actualizado = json.decodeFromString(ProductoDto.serializer(), stockRes.bodyAsText())
        assertEquals(99, actualizado.stock)
    }

    @Test
    fun `flujo pedido crear confirmar y entregar por QR`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")
        val emp = login("empleado@upt.edu.mx", "Empleado123!")

        val pedido = crearPedido(alumno.token, productoId = 1, cantidad = 2)
        assertEquals(EstadoPedido.PENDIENTE_CONFIRMACION, pedido.estado)
        assertTrue(pedido.total > 0)
        assertNotNull(pedido.codigoQr)

        // Las fechas de negocio viajan en UTC explícito (Z), sin depender de la zona del servidor.
        val creadoEn = pedido.creadoEn!!
        val confirmacionExpiraEn = pedido.confirmacionExpiraEn!!
        assertTrue(creadoEn.endsWith("Z"), "creadoEn debe terminar en Z: $creadoEn")
        assertTrue(confirmacionExpiraEn.endsWith("Z"), "confirmacionExpiraEn debe terminar en Z")
        val creado = Instant.parse(creadoEn)
        val expira = Instant.parse(confirmacionExpiraEn)
        assertEquals(5, (expira - creado).inWholeMinutes)

        // Confirmar (Voy por él)
        val confRes = client.post("/pedidos/${pedido.id}/confirmar") { bearer(alumno.token) }
        assertEquals(HttpStatusCode.OK, confRes.status, confRes.bodyAsText())
        val confirmado = json.decodeFromString(PedidoDto.serializer(), confRes.bodyAsText())
        assertEquals(EstadoPedido.EN_PREPARACION, confirmado.estado)
        assertTrue(confirmado.confirmadoEn!!.endsWith("Z"))

        // Empleado pasa a LISTO
        val listoRes = client.patch("/empleado/pedidos/${pedido.id}/estado") {
            bearer(emp.token)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(CambiarEstadoRequest.serializer(), CambiarEstadoRequest(EstadoPedido.LISTO)))
        }
        assertEquals(HttpStatusCode.OK, listoRes.status, listoRes.bodyAsText())
        val listo = json.decodeFromString(PedidoDto.serializer(), listoRes.bodyAsText())
        assertEquals(EstadoPedido.LISTO, listo.estado)
        assertTrue(listo.limiteRecogida!!.endsWith("Z"))

        // Validar QR -> ENTREGADO
        val qrRes = client.post("/empleado/pedidos/validar-qr") {
            bearer(emp.token)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(ValidarQrRequest.serializer(), ValidarQrRequest(pedido.codigoQr!!)))
        }
        assertEquals(HttpStatusCode.OK, qrRes.status, qrRes.bodyAsText())
        val entregado = json.decodeFromString(PedidoDto.serializer(), qrRes.bodyAsText())
        assertEquals(EstadoPedido.ENTREGADO, entregado.estado)
        assertTrue(entregado.entregadoEn!!.endsWith("Z"))
    }

    @Test
    fun `transicion invalida es rechazada`() = testApplication {
        setupDb()
        application { testModule() }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")
        val emp = login("empleado@upt.edu.mx", "Empleado123!")
        val pedido = crearPedido(alumno.token, productoId = 2)

        // PENDIENTE_CONFIRMACION -> LISTO no es válido (debe pasar por EN_PREPARACION)
        val bad = client.patch("/empleado/pedidos/${pedido.id}/estado") {
            bearer(emp.token)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(CambiarEstadoRequest.serializer(), CambiarEstadoRequest(EstadoPedido.LISTO)))
        }
        assertEquals(HttpStatusCode.Conflict, bad.status, bad.bodyAsText())
    }

    @Test
    fun `confirmacion expira y job cancela`() = testApplication {
        setupDb()
        val config = testConfig(confirmacionMin = 5)
        lateinit var srv: Srv
        application { srv = testModule(config) }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")
        val pedido = crearPedido(alumno.token, productoId = 3)

        // Forzar creadoEn al pasado (hace 10 minutos) para simular expiración
        transaction {
            val old = ahoraUtc().toInstantUtc().minus(10, DateTimeUnit.MINUTE, TimeZone.UTC).toLocalDateTimeUtc()
            PedidosTable.update({ PedidosTable.id eq pedido.id }) {
                it[creadoEn] = old
            }
        }

        val cancelados = srv.pedidos.cancelarPendientesExpirados()
        assertEquals(1, cancelados)

        val detalle = client.get("/pedidos/${pedido.id}") { bearer(alumno.token) }
        assertEquals(HttpStatusCode.OK, detalle.status)
        val actualizado = json.decodeFromString(PedidoDto.serializer(), detalle.bodyAsText())
        assertEquals(EstadoPedido.CANCELADO, actualizado.estado)
    }

    @Test
    fun `no recogido genera incumplimiento y escala reputacion`() = testApplication {
        setupDb()
        val config = testConfig(confirmacionMin = 5, limiteMin = 30)
        lateinit var srv: Srv
        application { srv = testModule(config) }
        val alumno = login("alumno1@upt.edu.mx", "Alumno123!")
        val emp = login("empleado@upt.edu.mx", "Empleado123!")

        suspend fun crearListoYExpirar(): PedidoDto {
            val p = crearPedido(alumno.token, productoId = 1)
            client.post("/pedidos/${p.id}/confirmar") { bearer(alumno.token) }
            client.patch("/empleado/pedidos/${p.id}/estado") {
                bearer(emp.token); contentType(ContentType.Application.Json)
                setBody(json.encodeToString(CambiarEstadoRequest.serializer(), CambiarEstadoRequest(EstadoPedido.LISTO)))
            }
            // vencer limite_recogida
            transaction {
                val old = ahoraUtc().toInstantUtc().minus(5, DateTimeUnit.MINUTE, TimeZone.UTC).toLocalDateTimeUtc()
                PedidosTable.update({ PedidosTable.id eq p.id }) { it[limiteRecogida] = old }
            }
            return p
        }

        // 1er incumplimiento -> ADVERTIDO
        val p1 = crearListoYExpirar()
        val marcados1 = srv.pedidos.marcarNoRecogidosExpirados()
        assertTrue(marcados1 >= 1)
        val me1 = json.decodeFromString(UsuarioDto.serializer(), client.get("/me") { bearer(alumno.token) }.bodyAsText())
        assertEquals(ReputacionEstado.ADVERTIDO, me1.reputacionEstado)

        // 2do -> RESTRINGIDO (7 días)
        val p2 = crearListoYExpirar()
        srv.pedidos.marcarNoRecogidosExpirados()
        val me2 = json.decodeFromString(UsuarioDto.serializer(), client.get("/me") { bearer(alumno.token) }.bodyAsText())
        assertEquals(ReputacionEstado.RESTRINGIDO, me2.reputacionEstado)
        assertNotNull(me2.restringidoHasta)

        // Mientras está restringido no puede pedir
        val bloqueadoRestriccion = client.post("/pedidos") {
            bearer(alumno.token)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(CrearPedidoRequest.serializer(), CrearPedidoRequest(listOf(PedidoItemRequest(1, 1)))))
        }
        assertEquals(HttpStatusCode.Forbidden, bloqueadoRestriccion.status, bloqueadoRestriccion.bodyAsText())

        // Simular que ya pasaron los 7 días de restricción (pero los 2 incumplimientos siguen en ventana de 30 días)
        transaction {
            val pasado = ahoraUtc().toInstantUtc().minus(1, DateTimeUnit.DAY, TimeZone.UTC).toLocalDateTimeUtc()
            UsuariosTable.update({ UsuariosTable.id eq alumno.usuario.id }) { it[restringidoHasta] = pasado }
        }

        // 3er -> SOLO_PRESENCIAL
        val p3 = crearListoYExpirar()
        srv.pedidos.marcarNoRecogidosExpirados()
        val me3 = json.decodeFromString(UsuarioDto.serializer(), client.get("/me") { bearer(alumno.token) }.bodyAsText())
        assertEquals(ReputacionEstado.SOLO_PRESENCIAL, me3.reputacionEstado)

        // No puede crear pedido anticipado
        val bloqueado = client.post("/pedidos") {
            bearer(alumno.token)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(CrearPedidoRequest.serializer(), CrearPedidoRequest(listOf(PedidoItemRequest(1, 1)))))
        }
        assertEquals(HttpStatusCode.Forbidden, bloqueado.status, bloqueado.bodyAsText())
    }
}
