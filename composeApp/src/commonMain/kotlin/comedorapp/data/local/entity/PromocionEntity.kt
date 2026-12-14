package comedorapp.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "promociones")
data class PromocionEntity(
    @PrimaryKey val id: Int,
    val titulo: String,
    val descripcion: String = "",
    val precioCombo: Double,
    val vigenteHasta: String? = null,
    val activa: Boolean = true,
    val precioNormalTotal: Double = 0.0,
    val ahorro: Double = 0.0,
)
