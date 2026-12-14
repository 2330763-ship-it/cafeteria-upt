package comedorapp.ui.historial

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import comedorapp.shared.PedidoProductoDto
import comedorapp.ui.ComedorViewModel
import comedorapp.ui.components.EmptyState
import comedorapp.ui.components.ErrorState
import comedorapp.ui.components.EstadoBadge
import comedorapp.ui.components.LoadingState

/** Historial de pedidos del estudiante (más recientes primero). */
@Composable
fun HistorialScreen(
    vm: ComedorViewModel,
    modifier: Modifier = Modifier,
    onCalificarProducto: (PedidoProductoDto) -> Unit = {},
    onPedidoClick: (PedidoDto) -> Unit = {},
) {
    when (val estado = vm.pedidos) {
        is UiState.Loading -> LoadingState(modifier = modifier, mensaje = "Cargando tu historial…")
        is UiState.Failure -> ErrorState(
            mensaje = estado.message,
            modifier = modifier,
            onReintentar = { vm.recargarPedidos() },
        )

        is UiState.Success ->
            if (estado.data.isEmpty()) {
                EmptyState(
                    titulo = "Sin pedidos todavía",
                    mensaje = "Cuando hagas tu primer pedido aparecerá aquí con su estado y total.",
                    modifier = modifier.fillMaxSize(),
                    icon = Icons.Filled.History,
                )
            } else {
                LazyColumn(
                    modifier = modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    vm.syncMensaje?.let { msg ->
                        item(key = "sync") {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                            }
                        }
                    }
                    items(estado.data, key = { it.id }) { pedido ->
                        PedidoHistorialCard(pedido, onCalificarProducto, onClick = { onPedidoClick(pedido) })
                    }
                }
            }
    }
}

@Composable
private fun PedidoHistorialCard(
    pedido: PedidoDto,
    onCalificarProducto: (PedidoProductoDto) -> Unit,
    onClick: () -> Unit,
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Pedido #${pedido.id}",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                EstadoBadge(pedido.estado)
            }
            pedido.creadoEn?.let {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = it.fechaCorta(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = pedido.items.resumenArticulos(),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            val articulos = pedido.cantidadArticulos()
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (articulos == 1) "1 artículo" else "$articulos artículos",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = pedido.total.aMoneda(),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
            }

            if (pedido.estado == EstadoPedido.ENTREGADO && pedido.items.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(Modifier.height(6.dp))
                Text("Calificar productos", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "Cuéntanos qué tal estuvo tu pedido.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                pedido.items.forEach { item ->
                    TextButton(
                        onClick = { onCalificarProducto(item) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = item.nombreProducto,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "Calificar",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}
