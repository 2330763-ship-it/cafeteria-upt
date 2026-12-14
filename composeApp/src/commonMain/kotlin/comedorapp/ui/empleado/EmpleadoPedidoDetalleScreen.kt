package comedorapp.ui.empleado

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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import comedorapp.models.aMoneda
import comedorapp.models.cantidadArticulos
import comedorapp.models.fechaCorta
import comedorapp.models.resumenArticulos
import comedorapp.models.tiempoPreparacionMax
import comedorapp.platform.PlatformBackHandler
import comedorapp.shared.EstadoPedido
import comedorapp.shared.PedidoDto
import comedorapp.ui.ComedorViewModel
import comedorapp.ui.components.EstadoBadge
import comedorapp.ui.components.TiempoPreparacionBadge
import kotlin.math.roundToInt

/** Detalle de un pedido para el empleado: artículos, llegada y transiciones válidas. */
@Composable
fun EmpleadoPedidoDetalleScreen(
    pedido: PedidoDto,
    vm: ComedorViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PlatformBackHandler(onBack = onBack)
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
            }
            Text(
                text = "Pedido #${pedido.id}",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            EstadoBadge(pedido.estado)
        }

        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                pedido.nombreUsuario?.let {
                    Text(it, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(2.dp))
                }
                pedido.creadoEn?.let {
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
                        text = "Recoger antes de: ${it.fechaCorta()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    text = pedido.resumenArticulos(),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                val cantidadArticulos = pedido.cantidadArticulos()
                Text(
                    text = if (cantidadArticulos == 1) "1 artículo" else "$cantidadArticulos artículos",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(12.dp))
                HorizontalDivider()
                Spacer(Modifier.height(12.dp))

                pedido.promociones.forEach { promo ->
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "${promo.nombrePromocion} x${promo.cantidad}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = (promo.precioUnitario * promo.cantidad).aMoneda(),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        if (promo.componentes.isNotEmpty()) {
                            Text(
                                text = "Incluye: " + promo.componentes.joinToString(", ") { "${it.nombreProducto} x${it.cantidad}" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                pedido.items.forEach { item ->
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                        Text(
                            text = "${item.cantidad}x ${item.nombreProducto}",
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
                    Text("Total", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text(
                        text = pedido.total.aMoneda(),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }

                val tiempoMax = pedido.tiempoPreparacionMax()
                if (tiempoMax != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Tiempo estimado:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TiempoPreparacionBadge(tiempo = tiempoMax, compacto = true)
                    }
                }
            }
        }

        LlegadaEmpleadoCard(pedido)

        ChatEmpleadoCard(pedido = pedido, vm = vm)

        vm.empleadoError?.let { mensaje ->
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
                    Text(mensaje, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = { vm.limpiarMensajeEmpleado() }) { Text("OK") }
                }
            }
        }
        vm.empleadoMensaje?.let { mensaje ->
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = mensaje,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }

        when (pedido.estado) {
            EstadoPedido.EN_PREPARACION -> {
                Button(
                    onClick = { vm.cambiarEstadoEmpleado(pedido.id, EstadoPedido.LISTO) },
                    enabled = !vm.empleadoAccionLoading,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Text(if (vm.empleadoAccionLoading) "Actualizando…" else "Marcar como listo")
                }
                OutlinedButton(
                    onClick = { vm.cambiarEstadoEmpleado(pedido.id, EstadoPedido.CANCELADO) },
                    enabled = !vm.empleadoAccionLoading,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) { Text("Cancelar pedido") }
            }

            EstadoPedido.LISTO -> {
                Button(
                    onClick = { vm.cambiarEstadoEmpleado(pedido.id, EstadoPedido.ENTREGADO) },
                    enabled = !vm.empleadoAccionLoading,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Text(if (vm.empleadoAccionLoading) "Actualizando…" else "Marcar como entregado")
                }
                OutlinedButton(
                    onClick = { vm.cambiarEstadoEmpleado(pedido.id, EstadoPedido.NO_RECOGIDO) },
                    enabled = !vm.empleadoAccionLoading,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) { Text("No recogido") }
            }

            EstadoPedido.PENDIENTE_CONFIRMACION -> Text(
                text = "El estudiante aún no confirma su pedido.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            else -> Unit
        }
    }
}

@Composable
private fun ChatEmpleadoCard(pedido: PedidoDto, vm: ComedorViewModel) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Chat,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Chat con el estudiante",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                if (pedido.mensajesNoLeidos > 0) {
                    Badge { Text(pedido.mensajesNoLeidos.toString()) }
                }
            }
            Text(
                text = "Responde dudas sobre el pedido. Los mensajes se envían como \"Cafetería\".",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = { vm.abrirChat(pedido) },
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (pedido.mensajesNoLeidos > 0) "Ver mensajes nuevos" else "Abrir chat")
            }
        }
    }
}

@Composable
private fun LlegadaEmpleadoCard(pedido: PedidoDto) {
    val llegada = pedido.llegada
    if (llegada == null) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "El estudiante todavía no ha marcado \"Ya llegué\".",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(12.dp),
            )
        }
        return
    }

    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.DirectionsWalk,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("El estudiante ya llegó", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    text = "A ${llegada.distanciaMetros.roundToInt()} m de la cafetería",
                    style = MaterialTheme.typography.bodySmall,
                )
                llegada.fecha?.let {
                    Text(
                        text = it.fechaCorta(),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}
