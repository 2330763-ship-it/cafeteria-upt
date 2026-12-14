package comedorapp.models

import comedorapp.shared.EstadoPedido
import comedorapp.shared.PedidoDto
import comedorapp.shared.PedidoProductoDto
import comedorapp.shared.ReputacionEstado
import comedorapp.shared.TiempoPreparacion
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.math.abs
import kotlin.math.round

/** Formatea un precio como moneda mexicana simple: `$35.00`. */
fun Double.aMoneda(): String {
    val centavos = round(this * 100).toLong()
    val signo = if (centavos < 0) "-" else ""
    val abs = abs(centavos)
    return "$signo$${abs / 100}.${(abs % 100).toString().padStart(2, '0')}"
}

/**
 * Convierte un ISO-8601 UTC (`2026-05-13T14:30:00Z`) a la zona horaria del
 * dispositivo (`America/Mexico_City` en el teléfono) y lo muestra breve.
 *
 * Si el texto no trae offset (datos antiguos en caché), se conserva tal cual.
 */
fun String.fechaCorta(zona: TimeZone = TimeZone.currentSystemDefault()): String {
    val local = runCatching { Instant.parse(this).toLocalDateTime(zona) }
        .getOrElse { runCatching { LocalDateTime.parse(this) }.getOrNull() }
        ?: return replace('T', ' ').take(16)
    val hh = local.hour.toString().padStart(2, '0')
    val mm = local.minute.toString().padStart(2, '0')
    return "${local.date} $hh:$mm"
}

/** Solo la hora (`HH:mm`) en la zona del dispositivo, para burbujas de chat. */
fun String.horaCorta(zona: TimeZone = TimeZone.currentSystemDefault()): String {
    val local = runCatching { Instant.parse(this).toLocalDateTime(zona) }
        .getOrElse { runCatching { LocalDateTime.parse(this) }.getOrNull() }
        ?: return replace('T', ' ').takeLast(5)
    val hh = local.hour.toString().padStart(2, '0')
    val mm = local.minute.toString().padStart(2, '0')
    return "$hh:$mm"
}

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


fun List<TiempoPreparacion>.maxTiempo(): TiempoPreparacion? =
    this.maxByOrNull { it.minutosMax }

/** Resumen corto y legible de los artículos/combos de un pedido. */
fun List<PedidoProductoDto>.resumenArticulos(maxVisibles: Int = 2): String {
    if (isEmpty()) return "Sin artículos"
    val visibles = take(maxVisibles).joinToString(", ") { "${it.nombreProducto} x${it.cantidad}" }
    val restantes = size - maxVisibles
    return if (restantes > 0) "$visibles +$restantes más" else visibles
}

fun PedidoDto.resumenArticulos(maxVisibles: Int = 2): String {
    val lineas = promociones.map { "${it.nombrePromocion} x${it.cantidad}" } +
        items.map { "${it.nombreProducto} x${it.cantidad}" }
    if (lineas.isEmpty()) return "Sin artículos"
    val visibles = lineas.take(maxVisibles).joinToString(", ")
    val restantes = lineas.size - maxVisibles
    return if (restantes > 0) "$visibles +$restantes más" else visibles
}

fun PedidoDto.cantidadArticulos(): Int =
    items.sumOf { it.cantidad } + promociones.sumOf { promo ->
        if (promo.componentes.isNotEmpty()) promo.componentes.sumOf { it.cantidad }
        else promo.cantidad
    }

fun PedidoDto.tiempoPreparacionMax(): TiempoPreparacion? =
    (items.map { it.tiempoPreparacion } +
        promociones.flatMap { promo -> promo.componentes.map { it.tiempoPreparacion } })
        .maxTiempo()
