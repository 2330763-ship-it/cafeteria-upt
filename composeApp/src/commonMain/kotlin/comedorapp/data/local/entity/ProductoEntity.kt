package comedorapp.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "productos")
data class ProductoEntity(
    @PrimaryKey val id: Int,
    val categoriaId: Int,
    val nombre: String,
    val descripcion: String = "",
    val precio: Double,
    val disponible: Boolean = true,
    val empaquetado: Boolean = false,
    val imagenUrl: String? = null,
    val stock: Int = 0,
    val calificacionPromedio: Double? = null,
    val tiempoPreparacion: String = "INMEDIATO",
)
