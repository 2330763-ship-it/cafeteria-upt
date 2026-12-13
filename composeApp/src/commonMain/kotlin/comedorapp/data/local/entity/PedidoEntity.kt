package comedorapp.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "pedidos")
data class PedidoEntity(
    @PrimaryKey val id: Int,
    val usuarioId: Int,
    val nombreUsuario: String? = null,
    val estado: String,
    val total: Double,
    val horaRecogida: String? = null,
    val codigoQr: String? = null,
    val creadoEn: String? = null,
    val confirmadoEn: String? = null,
    val confirmacionExpiraEn: String? = null,
    val limiteRecogida: String? = null,
    val entregadoEn: String? = null,
    // Llegada registrada por el servidor (GPS validado). Null si aún no llega.
    val llegadaLatitud: Double? = null,
    val llegadaLongitud: Double? = null,
    val llegadaDistancia: Double? = null,
    val llegadaFecha: String? = null,
    // Mensajes de chat sin leer para el usuario que consulta (se calcula en el servidor).
    val mensajesNoLeidos: Int = 0,
)
