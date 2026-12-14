package comedorapp.ui.empleado

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import comedorapp.models.UiState
import comedorapp.models.aMoneda
import comedorapp.models.cantidadArticulos
import comedorapp.models.fechaCorta
import comedorapp.models.resumenArticulos
import comedorapp.shared.EstadoPedido
import comedorapp.shared.PedidoDto
import comedorapp.ui.ComedorViewModel
import comedorapp.ui.components.EmptyState
import comedorapp.ui.components.ErrorState
import comedorapp.ui.components.EstadoBadge
import comedorapp.ui.components.LoadingState

private val FILTROS_EMPLEADO = listOf(
    EstadoPedido.EN_PREPARACION to "En preparación",
    EstadoPedido.LISTO to "Listos",
    EstadoPedido.ENTREGADO to "Entregados",
)

/** Lista de pedidos para empleados, filtrada por estado y refrescada por polling. */
@Composable
fun EmpleadoPedidosScreen(
    vm: ComedorViewModel,
    onPedidoClick: (PedidoDto) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FILTROS_EMPLEADO.forEach { (estado, etiqueta) ->
                FilterChip(
                    selected = vm.empleadoFiltro == estado,
                    onClick = { vm.seleccionarFiltroEmpleado(estado) },
                    label = { Text(etiqueta) },
                )
            }
        }

        vm.empleadoError?.let { mensaje ->
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(mensaje, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = { vm.limpiarMensajeEmpleado() }) { Text("OK") }
                }
            }
        }

        when (val estado = vm.empleadoPedidos) {
            is UiState.Loading -> LoadingState(modifier = Modifier.weight(1f), mensaje = "Cargando pedidos…")
            is UiState.Failure -> ErrorState(
                mensaje = estado.message,
                modifier = Modifier.weight(1f),
                onReintentar = { vm.cargarPedidosEmpleado() },
            )

            is UiState.Success ->
                if (estado.data.isEmpty()) {
                    EmptyState(
                        titulo = "Sin pedidos en este estado",
                        mensaje = "Los pedidos aparecerán aquí automáticamente cuando cambien de estado.",
                        modifier = Modifier.weight(1f),
                        icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(estado.data, key = { it.id }) { pedido ->
                            PedidoEmpleadoCard(pedido = pedido, onClick = { onPedidoClick(pedido) })
                        }
                    }
                }
        }
    }
}

@Composable
private fun PedidoEmpleadoCard(pedido: PedidoDto, onClick: () -> Unit) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Pedido #${pedido.id}",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                EstadoBadge(pedido.estado)
            }
            pedido.nombreUsuario?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = pedido.items.resumenArticulos(),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val articulos = pedido.cantidadArticulos()
                Text(
                    text = if (articulos == 1) "1 artículo" else "$articulos artículos",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = pedido.total.aMoneda(),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (pedido.llegada != null) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        androidx.compose.material3.Icon(
                            imageVector = Icons.AutoMirrored.Filled.DirectionsWalk,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "El estudiante ya llegó",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
            if (pedido.mensajesNoLeidos > 0) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        androidx.compose.material3.Icon(
                            imageVector = Icons.AutoMirrored.Filled.Chat,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (pedido.mensajesNoLeidos == 1) {
                                "1 mensaje nuevo del estudiante"
                            } else {
                                "${pedido.mensajesNoLeidos} mensajes nuevos del estudiante"
                            },
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
            pedido.creadoEn?.let {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = it.fechaCorta(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
