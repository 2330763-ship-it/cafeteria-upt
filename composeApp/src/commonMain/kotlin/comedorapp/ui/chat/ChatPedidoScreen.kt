package comedorapp.ui.chat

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import comedorapp.models.horaCorta
import comedorapp.platform.PlatformBackHandler
import comedorapp.shared.MensajePedidoDto
import comedorapp.ui.ComedorViewModel
import comedorapp.ui.components.EmptyState
import comedorapp.ui.components.LoadingState

/**
 * Chat del pedido entre estudiante y cafetería.
 *
 * Requiere conexión: no se guarda en Room. Mientras está visible consulta
 * mensajes cada 4 segundos (el polling se cancela al cerrar la pantalla).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatPedidoScreen(
    vm: ComedorViewModel,
    onBack: () -> Unit,
) {
    val pedido = vm.chatPedido ?: return
    PlatformBackHandler(onBack = onBack)
    var texto by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val mensajes = vm.mensajesChat
    val pendiente = vm.mensajePendienteChat
    val totalBurbujas = mensajes.size + if (pendiente != null) 1 else 0

    LaunchedEffect(totalBurbujas) {
        if (totalBurbujas > 0) listState.animateScrollToItem(totalBurbujas - 1)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Pedido #${pedido.id}", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (vm.chatPuedeEscribir) "Chat con la cafetería" else "Chat (solo lectura)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (!vm.chatPuedeEscribir) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Este pedido ya fue cerrado. Puedes leer la conversación, pero no enviar mensajes.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    vm.chatCargando && mensajes.isEmpty() ->
                        LoadingState(mensaje = "Cargando mensajes...")

                    mensajes.isEmpty() && pendiente == null ->
                        EmptyState(
                            titulo = "Aún no hay mensajes",
                            mensaje = "Escribe para coordinar la entrega de tu pedido con la cafetería.",
                            icon = Icons.AutoMirrored.Filled.Send,
                        )

                    else -> LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(mensajes, key = { it.id }) { mensaje ->
                            BurbujaMensaje(
                                mensaje = mensaje,
                                esMio = mensaje.emisorId == vm.usuario?.id,
                            )
                        }
                        if (pendiente != null) {
                            item(key = "pendiente") {
                                BurbujaPendiente(texto = pendiente)
                            }
                        }
                    }
                }
            }

            vm.chatError?.let { mensaje ->
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(mensaje, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = { vm.limpiarErrorChat() }) { Text("OK") }
                    }
                }
            }

            if (vm.chatPuedeEscribir) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    OutlinedTextField(
                        value = texto,
                        onValueChange = {
                            texto = it.take(300)
                            if (vm.chatError != null) vm.limpiarErrorChat()
                        },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("Escribe un mensaje...") },
                        maxLines = 3,
                        enabled = !vm.chatEnviando,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (texto.isNotBlank() && !vm.chatEnviando) {
                                    vm.enviarMensajeChat(texto)
                                    texto = ""
                                }
                            },
                        ),
                    )
                    Spacer(Modifier.width(8.dp))
                    FilledIconButton(
                        onClick = {
                            vm.enviarMensajeChat(texto)
                            texto = ""
                        },
                        enabled = texto.isNotBlank() && !vm.chatEnviando,
                    ) {
                        if (vm.chatEnviando) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Enviar")
                        }
                    }
                }
            } else {
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun BurbujaMensaje(mensaje: MensajePedidoDto, esMio: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (esMio) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            color = if (esMio) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            contentColor = if (esMio) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (esMio) 16.dp else 4.dp,
                bottomEnd = if (esMio) 4.dp else 16.dp,
            ),
            modifier = Modifier.widthIn(max = 280.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                if (!esMio) {
                    Text(
                        text = mensaje.nombreEmisor ?: "Cafetería",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(mensaje.texto, style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = mensaje.fecha?.horaCorta().orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.End),
                )
            }
        }
    }
}

@Composable
private fun BurbujaPendiente(texto: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 4.dp),
            modifier = Modifier.widthIn(max = 280.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(texto, style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = "Enviando...",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.align(Alignment.End),
                )
            }
        }
    }
}
