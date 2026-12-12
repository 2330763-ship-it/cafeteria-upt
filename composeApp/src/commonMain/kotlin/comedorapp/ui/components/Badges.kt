package comedorapp.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import comedorapp.models.etiqueta
import comedorapp.shared.EstadoPedido
import comedorapp.shared.ReputacionEstado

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
