package comedorapp.data.local.entity

import androidx.room.Entity

@Entity(tableName = "promocion_componentes", primaryKeys = ["promocionId", "productoId"])
data class PromocionComponenteEntity(
    val promocionId: Int,
    val productoId: Int,
    val nombreProducto: String,
    val cantidad: Int,
    val precioUnitario: Double,
    val tiempoPreparacion: String = "INMEDIATO",
    val empaquetado: Boolean = false,
    val disponible: Boolean = true,
    val stock: Int = 0,
)
