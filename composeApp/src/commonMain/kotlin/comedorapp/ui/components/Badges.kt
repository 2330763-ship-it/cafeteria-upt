package comedorapp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import comedorapp.models.etiqueta
import comedorapp.shared.EstadoPedido
import comedorapp.shared.ReputacionEstado
import comedorapp.shared.TiempoPreparacion

@Composable
private fun ColoresBadge(estado: EstadoPedido): Pair<Color, Color> = when (estado) {
    EstadoPedido.PENDIENTE_CONFIRMACION ->
        MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer

    EstadoPedido.EN_PREPARACION ->
        MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer

    EstadoPedido.LISTO ->
        MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer

    EstadoPedido.ENTREGADO ->
        MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant

    EstadoPedido.NO_RECOGIDO ->
        MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer

    EstadoPedido.CANCELADO ->
        MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
}

/** Etiqueta de color con el estado de un pedido. */
@Composable
fun EstadoBadge(
    estado: EstadoPedido,
    modifier: Modifier = Modifier,
) {
    val (contenedor, contenido) = ColoresBadge(estado)
    Surface(
        color = contenedor,
        contentColor = contenido,
        shape = MaterialTheme.shapes.small,
        modifier = modifier,
    ) {
        Text(
            text = estado.etiqueta(),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

/** Etiqueta de reputación del estudiante. */
@Composable
fun ReputacionBadge(
    estado: ReputacionEstado,
    modifier: Modifier = Modifier,
) {
    val (contenedor, contenido) = when (estado) {
        ReputacionEstado.NORMAL ->
            MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer

        ReputacionEstado.ADVERTIDO ->
            MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer

        ReputacionEstado.RESTRINGIDO, ReputacionEstado.SOLO_PRESENCIAL ->
            MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
    }
    Surface(
        color = contenedor,
        contentColor = contenido,
        shape = MaterialTheme.shapes.small,
        modifier = modifier,
    ) {
        Text(
            text = estado.etiqueta(),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

/** Punto de color + texto para el tiempo de preparación. */
@Composable
fun TiempoPreparacionBadge(
    tiempo: TiempoPreparacion,
    modifier: Modifier = Modifier,
    compacto: Boolean = false,
) {
    val color = when (tiempo) {
        TiempoPreparacion.INMEDIATO -> Color(0xFF2E7D32)   // verde
        TiempoPreparacion.DE_5_A_15 -> Color(0xFFF9A825)   // amarillo
        TiempoPreparacion.DE_10_A_25 -> Color(0xFFD81B60)  // rosa
    }
    val fondo = color.copy(alpha = 0.12f)
    Surface(
        color = fondo,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.small,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(if (compacto) 7.dp else 9.dp)
                    .background(color, CircleShape)
            )
            Text(
                text = tiempo.etiqueta(),
                style = if (compacto) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
            )
        }
    }
}
