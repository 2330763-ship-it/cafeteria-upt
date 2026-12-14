package comedorapp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import comedorapp.models.etiqueta
import comedorapp.shared.EstadoPedido

/** Línea de tiempo visual de los estados de un pedido. */
@Composable
fun EstadoPedidoTimeline(actual: EstadoPedido) {
    val pasos = listOf(
        EstadoPedido.PENDIENTE_CONFIRMACION,
        EstadoPedido.EN_PREPARACION,
        EstadoPedido.LISTO,
        EstadoPedido.ENTREGADO,
    )
    val terminal = actual == EstadoPedido.NO_RECOGIDO || actual == EstadoPedido.CANCELADO
    val indiceActual = pasos.indexOf(actual)

    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        pasos.forEachIndexed { index, paso ->
            val completado = !terminal && indiceActual >= index
            val esActual = actual == paso
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                esActual -> MaterialTheme.colorScheme.primary
                                completado -> MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            }
                        )
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = paso.etiqueta(),
                    style = if (esActual) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
                    fontWeight = if (esActual) FontWeight.Bold else FontWeight.Normal,
                    color = if (completado || esActual) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (index < pasos.lastIndex) {
                Box(
                    modifier = Modifier.padding(start = 6.dp).width(2.dp).height(14.dp)
                        .background(
                            if (!terminal && indiceActual > index) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                )
            }
        }
        if (terminal) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(MaterialTheme.colorScheme.error))
                Spacer(Modifier.width(10.dp))
                Text(
                    text = if (actual == EstadoPedido.NO_RECOGIDO) "No recogido" else "Cancelado",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
