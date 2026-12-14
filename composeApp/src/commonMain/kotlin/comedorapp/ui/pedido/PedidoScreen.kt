package comedorapp.ui.pedido

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Badge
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import comedorapp.models.UiState
import comedorapp.models.aMoneda
import comedorapp.models.cantidadArticulos
import comedorapp.models.fechaCorta
import comedorapp.models.resumenArticulos
import comedorapp.models.tiempoPreparacionMax
import comedorapp.shared.EstadoPedido
import comedorapp.shared.PedidoDto
import comedorapp.ui.ComedorViewModel
import comedorapp.ui.components.EmptyState
import comedorapp.ui.components.ErrorState
import comedorapp.ui.components.EstadoBadge
import comedorapp.ui.components.LoadingState
import comedorapp.ui.components.TiempoPreparacionBadge
import comedorapp.ui.components.generateQrBitmap
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Seguimiento del pedido activo: estado, QR, línea de tiempo y acciones. */
@Composable
fun PedidoScreen(
    vm: ComedorViewModel,
    onIrAlMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    DisposableEffect(Unit) {
        vm.iniciarPollingPedido()
        onDispose { vm.detenerPollingPedido() }
    }
    LaunchedEffect(Unit) {
        vm.actualizarPermisosSensores()
        vm.limpiarMensajeLlegada()
    }

    when (val estado = vm.pedidoActual) {
        is UiState.Loading -> LoadingState(modifier = modifier, mensaje = "Cargando tu pedido...")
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
                    accion = { Button(onClick = onIrAlMenu) { Text("Ir al menú") } },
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
    var ahoraMs by remember { mutableLongStateOf(Clock.System.now().toEpochMilliseconds()) }
    LaunchedEffect(pedido.id, pedido.estado) {
        while (true) {
            ahoraMs = Clock.System.now().toEpochMilliseconds()
            delay(1000)
        }
    }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        vm.syncMensaje?.let { msg ->
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
            }
        }

        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text = "Pedido #${pedido.id}", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    EstadoBadge(pedido.estado)
                }
                pedido.creadoEn?.let {
                    Spacer(Modifier.height(4.dp))
                    Text("Creado: ${it.fechaCorta()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                pedido.horaRecogida?.let {
                    Text("Hora de recogida: ${it.fechaCorta()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                pedido.limiteRecogida?.let {
                    Text("Recoge antes de: ${it.fechaCorta()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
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
                            Text("${promo.nombrePromocion} x${promo.cantidad}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text((promo.precioUnitario * promo.cantidad).aMoneda(), style = MaterialTheme.typography.bodyMedium)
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
                        Text("${item.cantidad}x ${item.nombreProducto}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text((item.precioUnitario * item.cantidad).aMoneda(), style = MaterialTheme.typography.bodyMedium)
                    }
                }

                Spacer(Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Total", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text(pedido.total.aMoneda(), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }

                val tiempoMax = pedido.tiempoPreparacionMax()
                if (tiempoMax != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Tiempo estimado de preparación:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                        TiempoPreparacionBadge(tiempo = tiempoMax, compacto = true)
                    }
                }
            }
        }

        // Cuenta regresiva
        if (pedido.estado == EstadoPedido.PENDIENTE_CONFIRMACION) {
            // El servidor calcula el fin de la ventana en UTC (confirmacionExpiraEn).
            // Fallback para pedidos antiguos en caché: creadoEn + 5 minutos.
            val limiteConfirmacionMs = pedido.confirmacionExpiraEn?.toEpochMillisUtc()
                ?: pedido.creadoEn?.toEpochMillisUtc()?.plus(5 * 60 * 1000)
            if (limiteConfirmacionMs != null) {
                val restante = (limiteConfirmacionMs - ahoraMs).coerceAtLeast(0L)
                CuentaRegresiva(
                    titulo = "Tiempo para confirmar",
                    restanteMs = restante,
                    urgente = restante <= 60_000,
                )
            }
        }
        if (pedido.estado == EstadoPedido.LISTO) {
            val limiteMs = pedido.limiteRecogida?.toEpochMillisUtc()
            if (limiteMs != null) {
                val restante = (limiteMs - ahoraMs).coerceAtLeast(0L)
                CuentaRegresiva(
                    titulo = "Tiempo para recoger",
                    restanteMs = restante,
                    urgente = restante <= 5 * 60_000,
                )
            }
        }

        // Línea de tiempo
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Estado del pedido", style = MaterialTheme.typography.titleMedium)
                TimelineEstado(pedido.estado)
            }
        }

        if (pedido.estado == EstadoPedido.LISTO) {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("¡Tu pedido está listo! Preséntate a recogerlo y muestra tu código.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(14.dp), textAlign = TextAlign.Center)
            }
        }

        if (pedido.estado == EstadoPedido.PENDIENTE_CONFIRMACION) {
            Text("Confirma que vas por tu pedido. Si no lo haces a tiempo, se cancelará automáticamente.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (pedido.estado == EstadoPedido.EN_PREPARACION) {
            Text("Estamos preparando tu pedido. Te avisaremos cuando está listo.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        LlegadaEstudianteCard(pedido = pedido, vm = vm)

        ChatPedidoCard(pedido = pedido, vm = vm)

        // QR generado en la app
        pedido.codigoQr?.let { codigo ->
            if (pedido.estado.esMostrarQr()) {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Código de recogida", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(12.dp))
                        val qr = remember(codigo) { generateQrBitmap(codigo, 512) }
                        if (qr != null) {
                            Image(bitmap = qr, contentDescription = "Código QR del pedido", modifier = Modifier.size(220.dp))
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(codigo, fontFamily = FontFamily.Monospace, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(6.dp))
                        Text("Preséntalo al empleado al recoger tu pedido.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    }
                }
            }
        }

        vm.pedidoError?.let { mensaje ->
            Surface(color = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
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
                ) { Text(if (vm.pedidoAccionLoading) "Confirmando..." else "Voy por él") }
                OutlinedButton(
                    onClick = { vm.cancelarPedido(pedido.id) },
                    enabled = !vm.pedidoAccionLoading,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) { Text("Cancelar pedido") }
            }
            EstadoPedido.EN_PREPARACION -> {
                OutlinedButton(
                    onClick = { vm.cancelarPedido(pedido.id) },
                    enabled = !vm.pedidoAccionLoading,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) { Text(if (vm.pedidoAccionLoading) "Cancelando..." else "Cancelar pedido") }
            }
            else -> Unit
        }
    }
}

@Composable
private fun LlegadaEstudianteCard(pedido: PedidoDto, vm: ComedorViewModel) {
    val llegada = pedido.llegada
    val permiteLlegada = pedido.estado == EstadoPedido.EN_PREPARACION ||
        pedido.estado == EstadoPedido.LISTO
    if (llegada == null && !permiteLlegada) return

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(8.dp))
                Text("¿Ya estás en la cafetería?", style = MaterialTheme.typography.titleMedium)
            }

            if (llegada != null) {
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
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Llegada registrada",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "El empleado ya sabe que estás aquí.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                text = "A ${llegada.distanciaMetros.roundToInt()} m de la cafetería",
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = "Marca tu llegada para que el empleado sepa que ya estás aquí. " +
                        "El servidor valida tu ubicación con el GPS del teléfono.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                vm.distanciaCafeteriaMetros?.let { distancia ->
                    Text(
                        text = "Estás a aproximadamente ${distancia.roundToInt()} m de la cafetería.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (vm.locationProvider.soportado) {
                    Button(
                        onClick = { vm.marcarLlegue(pedido.id) },
                        enabled = !vm.llegadaEnviando && !vm.ubicacionLoading,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.DirectionsWalk,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (vm.llegadaEnviando || vm.ubicacionLoading) "Obteniendo ubicación..."
                            else "Ya llegué",
                        )
                    }
                } else {
                    Text(
                        text = "La ubicación GPS solo está disponible en la app Android.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            vm.llegadaError?.let { mensaje ->
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(mensaje, style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (vm.permisoUbicacionBloqueado) {
                                OutlinedButton(onClick = { vm.abrirAjustesUbicacion() }) {
                                    Text("Abrir ajustes")
                                }
                            }
                            TextButton(onClick = { vm.limpiarMensajeLlegada() }) { Text("OK") }
                        }
                    }
                }
            }

            vm.llegadaMensaje?.let { mensaje ->
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = mensaje,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatPedidoCard(pedido: PedidoDto, vm: ComedorViewModel) {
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
                Text("Chat con la cafetería", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (pedido.mensajesNoLeidos > 0) {
                    Badge { Text(pedido.mensajesNoLeidos.toString()) }
                }
            }
            Text(
                text = "¿Tienes alguna duda sobre tu pedido? Escríbenos y te responderemos aquí.",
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
private fun CuentaRegresiva(titulo: String, restanteMs: Long, urgente: Boolean) {
    val totalSeg = (restanteMs / 1000).toInt()
    val min = totalSeg / 60
    val seg = totalSeg % 60
    val color = if (urgente) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Surface(
        color = if (urgente) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
        contentColor = if (urgente) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(titulo, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(
                text = "${min}:${seg.toString().padStart(2, '0')}",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = color,
            )
        }
    }
}

@Composable
private fun TimelineEstado(actual: EstadoPedido) {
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
                    text = paso.etiquetaCorta(),
                    style = if (esActual) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
                    fontWeight = if (esActual) FontWeight.Bold else FontWeight.Normal,
                    color = if (completado || esActual) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (index < pasos.lastIndex) {
                Box(
                    modifier = Modifier.padding(start = 6.dp).width(2.dp).height(14.dp)
                        .background(if (!terminal && indiceActual > index) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f) else MaterialTheme.colorScheme.surfaceVariant)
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

private fun EstadoPedido.etiquetaCorta(): String = when (this) {
    EstadoPedido.PENDIENTE_CONFIRMACION -> "Pendiente de confirmación"
    EstadoPedido.EN_PREPARACION -> "En preparación"
    EstadoPedido.LISTO -> "Listo para recoger"
    EstadoPedido.ENTREGADO -> "Entregado"
    EstadoPedido.NO_RECOGIDO -> "No recogido"
    EstadoPedido.CANCELADO -> "Cancelado"
}

private fun EstadoPedido.esMostrarQr(): Boolean =
    this == EstadoPedido.EN_PREPARACION || this == EstadoPedido.LISTO

private fun String.toEpochMillisUtc(): Long? = runCatching {
    Instant.parse(this).toEpochMilliseconds()
}.recoverCatching {
    // Compatibilidad con respuestas/caché antiguas sin sufijo Z.
    LocalDateTime.parse(this).toInstant(TimeZone.UTC).toEpochMilliseconds()
}.getOrNull()
