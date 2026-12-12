package comedorapp.ui.pedido

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import comedorapp.models.UiState
import comedorapp.models.aMoneda
import comedorapp.models.fechaCorta
import comedorapp.models.maxTiempo
import comedorapp.shared.EstadoPedido
import comedorapp.shared.PedidoDto
import comedorapp.ui.ComedorViewModel
import comedorapp.ui.components.EmptyState
import comedorapp.ui.components.ErrorState
import comedorapp.ui.components.EstadoBadge
import comedorapp.ui.components.LoadingState
import comedorapp.ui.components.TiempoPreparacionBadge

/** Seguimiento del pedido activo: estado, código de recogida y acciones. */
@Composable
fun PedidoScreen(
    vm: ComedorViewModel,
    onIrAlMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (val estado = vm.pedidoActual) {
        is UiState.Loading -> LoadingState(modifier = modifier, mensaje = "Cargando tu pedido…")
        is UiState.Failure -> ErrorState(
            mensaje = estado.message,
            modifier = modifier,
            onReintentar = { vm.recargarPedidos() },
        )

        is UiState.Success -> {
            val pedido = estado.data
            if (pedido == null) {
                EmptyState(
                    titulo = "No tienes un pedido activo",
                    mensaje = "Cuando realices un pedido podrás seguir su estado y ver tu código de recogida aquí.",
                    modifier = modifier.fillMaxSize(),
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    accion = {
                        Button(onClick = onIrAlMenu) { Text("Ir al menú") }
                    },
                )
            } else {
                PedidoActivo(pedido = pedido, vm = vm, modifier = modifier)
            }
        }
    }
}

@Composable
private fun PedidoActivo(
    pedido: PedidoDto,
    vm: ComedorViewModel,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Pedido #${pedido.id}",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                    )
                    EstadoBadge(pedido.estado)
                }
                pedido.creadoEn?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Creado: ${it.fechaCorta()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                pedido.horaRecogida?.let {
                    Text(
                        text = "Hora de recogida: ${it.fechaCorta()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                pedido.limiteRecogida?.let {
                    Text(
                        text = "Recoge antes de: ${it.fechaCorta()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Spacer(Modifier.height(12.dp))
                HorizontalDivider()
                Spacer(Modifier.height(12.dp))

                pedido.items.forEach { item ->
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                        Text(
                            text = "${item.cantidad}× ${item.nombreProducto}",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = (item.precioUnitario * item.cantidad).aMoneda(),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Total",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = pedido.total.aMoneda(),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
                val tiempoMax = pedido.items.map { it.tiempoPreparacion }.maxTiempo()
                if (tiempoMax != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Tiempo estimado de preparación:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TiempoPreparacionBadge(tiempo = tiempoMax, compacto = true)
                    }
                }
            }
        }

        if (pedido.estado == EstadoPedido.LISTO) {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "¡Tu pedido está listo! Preséntate a recogerlo y muestra tu código.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(14.dp),
                    textAlign = TextAlign.Center,
                )
            }
        }

        if (pedido.estado == EstadoPedido.PENDIENTE_CONFIRMACION) {
            Text(
                text = "Confirma que vas por tu pedido. Si no lo haces a tiempo, se cancelará automáticamente.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (pedido.estado == EstadoPedido.EN_PREPARACION) {
            Text(
                text = "Estamos preparando tu pedido. Te avisaremos cuando esté listo.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        pedido.codigoQr?.let { codigo ->
            if (pedido.estado.esMostrarQr()) {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.QrCode2,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(48.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Código de recogida",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = codigo,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Preséntalo al empleado al recoger tu pedido.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }

        vm.pedidoError?.let { mensaje ->
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(mensaje, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = { vm.limpiarErrorPedido() }) { Text("OK") }
                }
            }
        }

        when (pedido.estado) {
            EstadoPedido.PENDIENTE_CONFIRMACION -> {
                Button(
                    onClick = { vm.confirmarPedido(pedido.id) },
                    enabled = !vm.pedidoAccionLoading,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Text(if (vm.pedidoAccionLoading) "Confirmando…" else "Confirmar «Voy por él»")
                }
                OutlinedButton(
                    onClick = { vm.cancelarPedido(pedido.id) },
                    enabled = !vm.pedidoAccionLoading,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Text("Cancelar pedido")
                }
            }

            EstadoPedido.EN_PREPARACION -> {
                OutlinedButton(
                    onClick = { vm.cancelarPedido(pedido.id) },
                    enabled = !vm.pedidoAccionLoading,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Text(if (vm.pedidoAccionLoading) "Cancelando…" else "Cancelar pedido")
                }
            }

            else -> Unit
        }
    }
}

private fun EstadoPedido.esMostrarQr(): Boolean =
    this == EstadoPedido.EN_PREPARACION || this == EstadoPedido.LISTO
