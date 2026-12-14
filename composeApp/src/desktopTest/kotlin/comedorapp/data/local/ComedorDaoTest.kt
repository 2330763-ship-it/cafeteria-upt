package comedorapp.data.local

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import comedorapp.data.local.database.ComedorDatabase
import comedorapp.data.local.entity.CategoriaEntity
import comedorapp.data.local.entity.PedidoEntity
import comedorapp.data.local.entity.PedidoProductoEntity
import comedorapp.data.local.entity.PedidoPromocionComponenteEntity
import comedorapp.data.local.entity.PedidoPromocionEntity
import comedorapp.data.local.entity.ProductoEntity
import comedorapp.data.local.entity.PromocionComponenteEntity
import comedorapp.data.local.entity.PromocionEntity
import comedorapp.data.local.entity.UsuarioEntity
import comedorapp.data.local.toDto
import comedorapp.data.local.toEntity
import comedorapp.data.local.toItemEntities
import comedorapp.shared.CategoriaDto
import comedorapp.shared.EstadoPedido
import comedorapp.shared.PedidoDto
import comedorapp.shared.PedidoProductoDto
import comedorapp.shared.ProductoDto
import comedorapp.shared.ReputacionEstado
import comedorapp.shared.Rol
import comedorapp.shared.TiempoPreparacion
import comedorapp.shared.UsuarioDto
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ComedorDaoTest {
    private lateinit var db: ComedorDatabase

    @BeforeTest
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder<ComedorDatabase>()
            .setDriver(BundledSQLiteDriver())
            .build()
    }

    @AfterTest
    fun tearDown() {
        db.close()
    }

    @Test
    fun usuarioDao_guardaObservaYLimpia() = runTest {
        val dao = db.usuarioDao()
        assertNull(dao.obtenerUsuario())

        dao.guardar(
            UsuarioEntity(
                id = 1,
                nombre = "Ana",
                correo = "ana@upt.edu.mx",
                rol = "ESTUDIANTE",
                reputacionEstado = "NORMAL",
                restringidoHasta = null,
            ),
        )

        val guardado = dao.obtenerUsuario()
        assertEquals("Ana", guardado?.nombre)
        assertEquals("ESTUDIANTE", dao.observarUsuario().first()?.rol)

        dao.limpiar()
        assertNull(dao.obtenerUsuario())
    }

    @Test
    fun productoDao_guardaYFiltraPorCategoria() = runTest {
        val dao = db.productoDao()
        dao.guardarCategorias(
            listOf(
                CategoriaEntity(1, "Bebidas"),
                CategoriaEntity(2, "Snacks"),
            ),
        )
        dao.guardarProductos(
            listOf(
                ProductoEntity(10, 1, "Agua", "Botella", 10.0, disponible = true, empaquetado = false, tiempoPreparacion = "INMEDIATO"),
                ProductoEntity(11, 2, "Galletas", "Paquete", 15.0, disponible = true, empaquetado = true, tiempoPreparacion = "DE_5_A_15"),
                ProductoEntity(12, 1, "Cafe", "Caliente", 18.0, disponible = false, empaquetado = false, tiempoPreparacion = "DE_10_A_25"),
            ),
        )

        val categorias = dao.observarCategorias().first()
        assertEquals(listOf("Bebidas", "Snacks"), categorias.map { it.nombre })

        val bebidas = dao.observarProductosPorCategoria(1).first()
        assertEquals(2, bebidas.size)
        assertTrue(bebidas.any { it.nombre == "Cafe" && it.tiempoPreparacion == "DE_10_A_25" })

        val todos = dao.observarProductos().first()
        assertEquals(3, todos.size)
    }

    @Test
    fun pedidoDao_reemplazaPedidosEItems() = runTest {
        val dao = db.pedidoDao()
        dao.reemplazarPedidos(
            pedidos = listOf(
                PedidoEntity(
                    id = 1,
                    usuarioId = 7,
                    nombreUsuario = "Ana",
                    estado = "CONFIRMADO",
                    total = 25.0,
                    horaRecogida = "2026-03-01T10:05:00Z",
                    codigoQr = "qr-1",
                    creadoEn = "2026-03-01T10:00:00Z",
                    confirmadoEn = "2026-03-01T10:01:00Z",
                    limiteRecogida = "2026-03-01T10:20:00Z",
                    entregadoEn = null,
                ),
                PedidoEntity(
                    id = 2,
                    usuarioId = 7,
                    nombreUsuario = "Ana",
                    estado = "PAGADO",
                    total = 40.0,
                    horaRecogida = null,
                    codigoQr = "qr-2",
                    creadoEn = "2026-03-01T11:00:00Z",
                    confirmadoEn = null,
                    limiteRecogida = null,
                    entregadoEn = null,
                ),
            ),
            items = listOf(
                PedidoProductoEntity(pedidoId = 1, productoId = 10, nombreProducto = "Agua", cantidad = 1, precioUnitario = 10.0, tiempoPreparacion = "INMEDIATO"),
                PedidoProductoEntity(pedidoId = 1, productoId = 11, nombreProducto = "Galletas", cantidad = 1, precioUnitario = 15.0, tiempoPreparacion = "DE_5_A_15"),
                PedidoProductoEntity(pedidoId = 2, productoId = 10, nombreProducto = "Agua", cantidad = 2, precioUnitario = 10.0, tiempoPreparacion = "INMEDIATO"),
            ),
        )

        val pedidos = dao.observarPedidos().first()
        assertEquals(2, pedidos.size)
        // Ordenado por creadoEn DESC
        assertEquals(2, pedidos.first().id)

        val itemsPedido1 = dao.observarItems(1).first()
        assertEquals(2, itemsPedido1.size)
        assertTrue(itemsPedido1.any { it.nombreProducto == "Galletas" && it.tiempoPreparacion == "DE_5_A_15" })

        // Reemplazo completo (no acumula)
        dao.reemplazarPedidos(
            pedidos = listOf(
                PedidoEntity(
                    id = 3, usuarioId = 7, nombreUsuario = "Ana", estado = "PENDIENTE_CONFIRMACION",
                    total = 10.0, horaRecogida = null, codigoQr = "qr-3", creadoEn = "2026-03-02T09:00:00Z",
                    confirmadoEn = null, limiteRecogida = null, entregadoEn = null,
                ),
            ),
            items = listOf(PedidoProductoEntity(pedidoId = 3, productoId = 10, nombreProducto = "Agua", cantidad = 1, precioUnitario = 10.0, tiempoPreparacion = "INMEDIATO")),
        )
        val despues = dao.observarPedidos().first()
        assertEquals(1, despues.size)
        assertEquals(3, despues.single().id)
        assertEquals(1, dao.observarTodosLosItems().first().size)
    }

    @Test
    fun mapeoProductoYPedido_conservaTiempoPreparacion() {
        val producto = ProductoDto(
            id = 5, categoriaId = 1, nombre = "Sandwich", descripcion = "Pollo", precio = 30.0,
            disponible = true, empaquetado = false, imagenUrl = null, stock = 10, calificacionPromedio = 4.5,
            tiempoPreparacion = TiempoPreparacion.DE_10_A_25,
        )
        val entity = producto.toEntity()
        assertEquals("DE_10_A_25", entity.tiempoPreparacion)
        assertEquals(TiempoPreparacion.DE_10_A_25, entity.toDto().tiempoPreparacion)

        val pedido = PedidoDto(
            id = 9, usuarioId = 1, nombreUsuario = "Ana", estado = EstadoPedido.EN_PREPARACION, total = 30.0,
            horaRecogida = null, codigoQr = "qr", creadoEn = "2026-03-01T10:00:00Z", confirmadoEn = null,
            confirmacionExpiraEn = "2026-03-01T10:05:00Z", limiteRecogida = null, entregadoEn = null,
            items = listOf(
                PedidoProductoDto(productoId = 5, nombreProducto = "Sandwich", cantidad = 1, precioUnitario = 30.0, tiempoPreparacion = TiempoPreparacion.DE_10_A_25),
            ),
        )
        val itemEntities = pedido.toItemEntities()
        assertEquals("DE_10_A_25", itemEntities.single().tiempoPreparacion)
        val reconstruido = pedido.toEntity().toDto(itemEntities)
        assertEquals(TiempoPreparacion.DE_10_A_25, reconstruido.items.single().tiempoPreparacion)
        assertEquals("2026-03-01T10:05:00Z", reconstruido.confirmacionExpiraEn)

        // Valor desconocido en DB no rompe (fallback seguro)
        val desconocido = ProductoEntity(6, 1, "X", "", 1.0, tiempoPreparacion = "RARO").toDto()
        assertEquals(TiempoPreparacion.INMEDIATO, desconocido.tiempoPreparacion)
    }

    @Test
    fun promocionesYPedidos_conComponentesSeGuardanYReconstruyen() = runTest {
        val productoDao = db.productoDao()
        val pedidoDao = db.pedidoDao()
        productoDao.guardarPromociones(
            listOf(
                PromocionEntity(
                    id = 1, titulo = "Combo torta", descripcion = "", precioCombo = 35.0,
                    precioNormalTotal = 40.0, ahorro = 5.0,
                ),
            ),
        )
        productoDao.guardarComponentesPromociones(
            listOf(
                PromocionComponenteEntity(1, 9, "Torta de jamón", 1, 30.0, "INMEDIATO"),
                PromocionComponenteEntity(1, 59, "Botella de agua 500 ml", 1, 10.0, "INMEDIATO"),
            ),
        )
        val promo = productoDao.observarPromociones().first().single()
        val componentes = productoDao.observarComponentesPromociones().first().filter { it.promocionId == promo.id }
        val promoDto = promo.toDto(componentes)
        assertEquals(2, promoDto.componentes.size)
        assertEquals(40.0, promoDto.precioNormalTotal)

        pedidoDao.reemplazarPedidos(
            pedidos = listOf(
                PedidoEntity(
                    id = 10, usuarioId = 1, nombreUsuario = "Ana", estado = "ENTREGADO",
                    total = 35.0, creadoEn = "2026-03-01T10:00:00Z", codigoQr = "qr-10",
                ),
            ),
            items = emptyList(),
            promociones = listOf(
                PedidoPromocionEntity(10, 1, "Combo torta", 1, 35.0),
            ),
            componentesPromociones = listOf(
                PedidoPromocionComponenteEntity(10, 1, 9, "Torta de jamón", 1, 30.0, "INMEDIATO"),
                PedidoPromocionComponenteEntity(10, 1, 59, "Botella de agua 500 ml", 1, 10.0, "INMEDIATO"),
            ),
        )
        val pedido = pedidoDao.observarPedidos().first().single()
        val promosPedido = pedidoDao.observarTodasLasPromociones().first()
        val compsPedido = pedidoDao.observarTodosLosComponentesPromociones().first()
        val promoPedido = promosPedido.single()
        assertEquals("Combo torta", promoPedido.nombrePromocion)
        assertEquals(2, compsPedido.count { it.promocionId == promoPedido.promocionId && it.pedidoId == pedido.id })
        assertTrue(compsPedido.any { it.nombreProducto == "Torta de jamón" })
    }
}
