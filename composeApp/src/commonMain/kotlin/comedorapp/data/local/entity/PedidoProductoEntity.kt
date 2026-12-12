package comedorapp.data.local.entity

import androidx.room.Entity

@Entity(tableName = "pedido_productos", primaryKeys = ["pedidoId", "productoId"])
data class PedidoProductoEntity(
    val pedidoId: Int,
    val productoId: Int,
    val nombreProducto: String,
    val cantidad: Int,
    val precioUnitario: Double,
    val tiempoPreparacion: String = "INMEDIATO",
)
