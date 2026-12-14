package comedorapp.server

import comedorapp.server.auth.ApiException
import comedorapp.server.config.AppConfig
import comedorapp.server.db.DatabaseFactory
import comedorapp.server.db.SeedData
import comedorapp.server.db.tables.UsuariosTable
import comedorapp.server.services.MenuService
import comedorapp.server.services.PedidoService
import comedorapp.server.services.ReputacionService
import comedorapp.shared.*
import kotlinx.coroutines.runBlocking
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import java.util.UUID
import kotlin.test.*

class PromocionesPedidoTest {

    private fun config() = AppConfig(
        jwtSecret = "test-secret-very-long-for-jwt-1234567890",
        jwtIssuer = "comedorapp-test",
        jwtAudience = "comedorapp-app",
        jwtRealm = "comedorapp",
        confirmacionMinutos = 5,
        limiteRecogidaMinutos = 30,
    )

    private class Ctx(val menu: MenuService, val pedidos: PedidoService, val alumnoId: Int)

    private fun setup(): Ctx {
        val db = Database.connect(
            url = "jdbc:h2:mem:promo_${UUID.randomUUID().toString().replace("-", "")};MODE=MYSQL;DB_CLOSE_DELAY=-1;",
            driver = "org.h2.Driver",
            user = "sa",
            password = "",
        )
        DatabaseFactory.initWithDatabase(db)
        SeedData.insertIfEmpty()
        SeedData.asegurarComponentesPromociones()
        val alumnoId = transactionId("alumno1@upt.edu.mx")
        return Ctx(MenuService(), PedidoService(config(), ReputacionService()), alumnoId)
    }

    private fun transactionId(correo: String): Int {
        var id = 0
        transaction {
            id = UsuariosTable.selectAll()
                .where { UsuariosTable.correo eq correo }
                .single()[UsuariosTable.id]
        }
        return id
    }

    private suspend fun productoPorNombre(menu: MenuService, nombre: String): ProductoDto =
        menu.listarProductos(null).first { it.nombre == nombre }

    private suspend fun promoDemo(menu: MenuService, titulo: String): PromocionDto =
        menu.listarPromociones().first { it.titulo == titulo }

    private suspend fun assertApiError(codigo: String, bloque: suspend () -> Unit) {
        val ex = assertFailsWith<ApiException> { bloque() }
        assertEquals(codigo, ex.codigo)
    }

    @Test
    fun `seed backfill crea componentes idempotentes de las promociones demo`() = runBlocking {
        val ctx = setup()
        val tortaCombo = promoDemo(ctx.menu, "Combo torta de jamón + agua 500 ml")
        assertEquals(2, tortaCombo.componentes.size)
        assertEquals(40.0, tortaCombo.precioNormalTotal)
        assertEquals(5.0, tortaCombo.ahorro)

        val hotDogCombo = promoDemo(ctx.menu, "Combo hot dog x3 + agua de sabor")
        assertEquals(2, hotDogCombo.componentes.size)
        assertEquals(80.0, hotDogCombo.precioNormalTotal)
        assertEquals(5.0, hotDogCombo.ahorro)

        assertEquals(0, SeedData.asegurarComponentesPromociones())
    }

    @Test
    fun `promocion con componentes crea, edita y valida precio`() = runBlocking {
        val ctx = setup()
        val torta = productoPorNombre(ctx.menu, "Torta de jamón")
        val agua = productoPorNombre(ctx.menu, "Botella de agua 500 ml")

        val base = PromocionRequest(
            titulo = "Combo prueba",
            descripcion = "Torta y agua",
            precioCombo = 35.0,
            componentes = listOf(
                PromocionComponenteRequest(torta.id, 1),
                PromocionComponenteRequest(agua.id, 1),
            ),
        )

        assertApiError("VALIDATION_ERROR") { ctx.menu.crearPromocion(base.copy(precioCombo = 0.0)) }
        assertApiError("INVALID_PROMO_PRICE") { ctx.menu.crearPromocion(base.copy(precioCombo = 50.0)) }
        assertApiError("VALIDATION_ERROR") { ctx.menu.crearPromocion(base.copy(componentes = emptyList())) }

        val creada = ctx.menu.crearPromocion(base)
        assertEquals(2, creada.componentes.size)
        assertEquals(40.0, creada.precioNormalTotal)
        assertEquals(5.0, creada.ahorro)

        val editada = ctx.menu.actualizarPromocion(
            creada.id,
            base.copy(
                titulo = "Combo editado",
                precioCombo = 30.0,
                componentes = listOf(
                    PromocionComponenteRequest(torta.id, 2),
                    PromocionComponenteRequest(agua.id, 1),
                ),
            ),
        )
        assertEquals("Combo editado", editada.titulo)
        assertEquals(2, editada.componentes.first { it.productoId == torta.id }.cantidad)
        assertEquals(70.0, editada.precioNormalTotal)
        assertEquals(40.0, editada.ahorro)

        assertApiError("INVALID_PROMO_PRICE") {
            ctx.menu.actualizarPromocion(creada.id, base.copy(precioCombo = 80.0))
        }
    }

    @Test
    fun `pedido con promocion usa precio combo descuenta stock y calcula tiempo`() = runBlocking {
        val ctx = setup()
        val promo = promoDemo(ctx.menu, "Combo hot dog x3 + agua de sabor")
        val hotDog = productoPorNombre(ctx.menu, "Hot dog (3 piezas)")
        val aguaSabor = productoPorNombre(ctx.menu, "Agua de sabor 1/2 L")

        val pedido = ctx.pedidos.crearPedido(
            ctx.alumnoId,
            CrearPedidoRequest(promociones = listOf(PedidoPromocionRequest(promo.id, 1))),
        )

        assertEquals(75.0, pedido.total)
        assertEquals(1, pedido.promociones.size)
        val combo = pedido.promociones.single()
        assertEquals(promo.titulo, combo.nombrePromocion)
        assertEquals(75.0, combo.precioUnitario)
        assertEquals(2, combo.componentes.size)
        assertTrue(pedido.items.isEmpty(), "Los componentes no deben duplicarse en items")

        val tiempo = (pedido.items + combo.componentes).map { it.tiempoPreparacion }.maxByOrNull { it.minutosMax }
        assertEquals(TiempoPreparacion.DE_10_A_25, tiempo)

        val stockHotDog = productoPorNombre(ctx.menu, "Hot dog (3 piezas)").stock
        val stockAgua = productoPorNombre(ctx.menu, "Agua de sabor 1/2 L").stock
        assertEquals(hotDog.stock - 1, stockHotDog)
        assertEquals(aguaSabor.stock - 1, stockAgua)
    }

    @Test
    fun `rechaza promocion inactiva y vencida`() = runBlocking {
        val ctx = setup()
        val torta = productoPorNombre(ctx.menu, "Torta de jamón")
        val base = PromocionRequest(
            titulo = "Combo temporal",
            precioCombo = 25.0,
            activa = false,
            componentes = listOf(PromocionComponenteRequest(torta.id, 1)),
        )
        val inactiva = ctx.menu.crearPromocion(base)
        assertApiError("PROMOTION_INACTIVE") {
            ctx.pedidos.crearPedido(
                ctx.alumnoId,
                CrearPedidoRequest(promociones = listOf(PedidoPromocionRequest(inactiva.id, 1))),
            )
        }

        val vencida = ctx.menu.crearPromocion(base.copy(titulo = "Combo vencido", activa = true, vigenteHasta = "2020-01-01T00:00:00Z"))
        assertApiError("PROMOTION_EXPIRED") {
            ctx.pedidos.crearPedido(
                ctx.alumnoId,
                CrearPedidoRequest(promociones = listOf(PedidoPromocionRequest(vencida.id, 1))),
            )
        }
    }

    @Test
    fun `rechaza promocion sin stock suficiente sin descontar`() = runBlocking {
        val ctx = setup()
        val torta = productoPorNombre(ctx.menu, "Torta de jamón")
        ctx.menu.actualizarStock(torta.id, 1)
        val promo = ctx.menu.crearPromocion(
            PromocionRequest(
                titulo = "Combo dos tortas",
                precioCombo = 50.0,
                componentes = listOf(PromocionComponenteRequest(torta.id, 2)),
            ),
        )
        assertApiError("INSUFFICIENT_STOCK") {
            ctx.pedidos.crearPedido(
                ctx.alumnoId,
                CrearPedidoRequest(promociones = listOf(PedidoPromocionRequest(promo.id, 1))),
            )
        }
        assertEquals(1, productoPorNombre(ctx.menu, "Torta de jamón").stock)
    }

    @Test
    fun `pedido mixto de productos y combos suma total y conserva ambos`() = runBlocking {
        val ctx = setup()
        val promo = promoDemo(ctx.menu, "Combo torta de jamón + agua 500 ml")
        val vaso = productoPorNombre(ctx.menu, "Vaso de fruta")

        val pedido = ctx.pedidos.crearPedido(
            ctx.alumnoId,
            CrearPedidoRequest(
                items = listOf(PedidoItemRequest(vaso.id, 2)),
                promociones = listOf(PedidoPromocionRequest(promo.id, 1)),
            ),
        )
        assertEquals(25.0 * 2 + 35.0, pedido.total)
        assertEquals(1, pedido.promociones.size)
        assertEquals(listOf(vaso.id), pedido.items.map { it.productoId })
        assertEquals(2, pedido.items.single().cantidad)
        assertEquals(vaso.stock - 2, productoPorNombre(ctx.menu, "Vaso de fruta").stock)
    }

    @Test
    fun `pedidos antiguos sin promociones siguen igual`() = runBlocking {
        val ctx = setup()
        val antiguo = ctx.pedidos.listarMisPedidos(ctx.alumnoId)
            .first { it.estado == EstadoPedido.LISTO }
        assertTrue(antiguo.promociones.isEmpty())
        assertEquals(2, antiguo.items.size)
        assertEquals(40.0, antiguo.total)
        assertEquals(setOf("Torta de jamón", "Botella de agua 500 ml"), antiguo.items.map { it.nombreProducto }.toSet())

        val pedidoNuevo = ctx.pedidos.crearPedido(
            ctx.alumnoId,
            CrearPedidoRequest(items = listOf(PedidoItemRequest(antiguo.items.first().productoId, 1))),
        )
        assertTrue(pedidoNuevo.promociones.isEmpty())
        assertEquals(1, pedidoNuevo.items.size)
    }
}
