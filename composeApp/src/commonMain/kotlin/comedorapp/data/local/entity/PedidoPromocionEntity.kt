package comedorapp.data.local.entity

import androidx.room.Entity

@Entity(tableName = "pedido_promociones", primaryKeys = ["pedidoId", "promocionId"])
data class PedidoPromocionEntity(
    val pedidoId: Int,
    val promocionId: Int,
    val nombrePromocion: String,
    val cantidad: Int,
    val precioUnitario: Double,
)

@Entity(
    tableName = "pedido_promocion_componentes",
    primaryKeys = ["pedidoId", "promocionId", "productoId"],
)
data class PedidoPromocionComponenteEntity(
    val pedidoId: Int,
    val promocionId: Int,
    val productoId: Int,
    val nombreProducto: String,
    val cantidad: Int,
    val precioUnitario: Double,
    val tiempoPreparacion: String = "INMEDIATO",
)
