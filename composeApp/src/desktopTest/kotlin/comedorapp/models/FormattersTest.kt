package comedorapp.models

import comedorapp.shared.EstadoPedido
import comedorapp.shared.PedidoDto
import comedorapp.shared.PedidoPromocionDto
import comedorapp.shared.PedidoProductoDto
import comedorapp.shared.TiempoPreparacion
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals

class FormattersTest {

    @Test
    fun `fechaCorta convierte UTC a la zona del dispositivo`() {
        val mexico = TimeZone.of("America/Mexico_City")
        assertEquals("2026-03-01 04:00", "2026-03-01T10:00:00Z".fechaCorta(mexico))
    }

    @Test
    fun `fechaCorta conserva fechas antiguas sin offset`() {
        assertEquals("2026-03-01 10:00", "2026-03-01T10:00:00".fechaCorta(TimeZone.UTC))
    }

    @Test
    fun `resumen y cantidad incluyen combos y productos`() {
        val pedido = PedidoDto(
            id = 1, usuarioId = 1, estado = EstadoPedido.ENTREGADO, total = 60.0,
            items = listOf(
                PedidoProductoDto(1, "Vaso de fruta", 1, 25.0, TiempoPreparacion.INMEDIATO),
            ),
            promociones = listOf(
                PedidoPromocionDto(
                    promocionId = 2, nombrePromocion = "Combo torta", cantidad = 1, precioUnitario = 35.0,
                    componentes = listOf(
                        PedidoProductoDto(9, "Torta de jamón", 1, 30.0, TiempoPreparacion.INMEDIATO),
                        PedidoProductoDto(59, "Botella de agua 500 ml", 1, 10.0, TiempoPreparacion.INMEDIATO),
                    ),
                ),
            ),
        )
        assertEquals("Combo torta x1, Vaso de fruta x1", pedido.resumenArticulos())
        assertEquals(3, pedido.cantidadArticulos())
        assertEquals(TiempoPreparacion.INMEDIATO, pedido.tiempoPreparacionMax())
    }
}
