package comedorapp.models

import comedorapp.shared.EstadoPedido
import comedorapp.shared.ReputacionEstado
import comedorapp.shared.TiempoPreparacion
import kotlin.math.abs
import kotlin.math.round

/** Formatea un precio como moneda mexicana simple: `$35.00`. */
fun Double.aMoneda(): String {
    val centavos = round(this * 100).toLong()
    val signo = if (centavos < 0) "-" else ""
    val abs = abs(centavos)
    return "$signo$${abs / 100}.${(abs % 100).toString().padStart(2, '0')}"
}

/** Convierte un ISO-8601 (`2026-05-13T14:30:00`) en algo legible breve. */
fun String.fechaCorta(): String = replace('T', ' ').take(16)

fun EstadoPedido.etiqueta(): String = when (this) {
    EstadoPedido.PENDIENTE_CONFIRMACION -> "Pendiente de confirmar"
    EstadoPedido.EN_PREPARACION -> "En preparación"
    EstadoPedido.LISTO -> "Listo para recoger"
    EstadoPedido.ENTREGADO -> "Entregado"
    EstadoPedido.NO_RECOGIDO -> "No recogido"
    EstadoPedido.CANCELADO -> "Cancelado"
}

/** Un pedido con estos estados todavía requiere seguimiento del usuario. */
fun EstadoPedido.esActivo(): Boolean =
    this == EstadoPedido.PENDIENTE_CONFIRMACION ||
        this == EstadoPedido.EN_PREPARACION ||
        this == EstadoPedido.LISTO

fun ReputacionEstado.etiqueta(): String = when (this) {
    ReputacionEstado.NORMAL -> "Normal"
    ReputacionEstado.ADVERTIDO -> "Advertido"
    ReputacionEstado.RESTRINGIDO -> "Restringido"
    ReputacionEstado.SOLO_PRESENCIAL -> "Solo presencial"
}

fun TiempoPreparacion.etiqueta(): String = when (this) {
    TiempoPreparacion.INMEDIATO -> "Inmediato"
    TiempoPreparacion.DE_5_A_15 -> "5-15 min"
    TiempoPreparacion.DE_10_A_25 -> "10-25 min"
}

fun List<TiempoPreparacion>.maxTiempo(): TiempoPreparacion? =
    this.maxByOrNull { it.minutosMax }
