package comedorapp.ui.asistente

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import comedorapp.models.aMoneda
import comedorapp.platform.PlatformBackHandler
import comedorapp.shared.ProductoDto
import comedorapp.ui.ComedorViewModel
import comedorapp.ui.MensajeAsistente

private val CHIPS_EJEMPLO = listOf(
    "Tengo \$50 y 10 minutos",
    "¿Qué hay empaquetado?",
    "¿Cómo pago?",
)

/**
 * Asistente de la cafetería. El historial vive en memoria en el ViewModel
 * (no en Room); si no hay red, se muestra un aviso claro.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AsistenteScreen(
    vm: ComedorViewModel,
    onBack: () -> Unit,
) {
    PlatformBackHandler(onBack = onBack)
    var texto by remember { mutableStateOf("") }
    val mensajes = vm.mensajesAsistente
    val listState = rememberLazyListState()

    LaunchedEffect(mensajes.size, vm.asistenteEnviando) {
        if (mensajes.isNotEmpty() || vm.asistenteEnviando) {
            listState.animateScrollToItem(
                (mensajes.size + if (vm.asistenteEnviando) 1 else 0).coerceAtLeast(1) - 1,
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Asistente", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Pregunta sobre el menú, pagos o tu pedido",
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
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (mensajes.isEmpty() && !vm.asistenteEnviando) {
                    BienvenidaAsistente(
                        onChip = { vm.enviarMensajeAsistente(it) },
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(mensajes.size) { indice ->
                            BurbujaAsistente(
                                mensaje = mensajes[indice],
                                onAgregar = { vm.agregarSugeridoAlCarrito(it) },
                            )
                        }
                        if (vm.asistenteEnviando) {
                            item(key = "escribiendo") { IndicadorEscribiendo() }
                        }
                    }
                }
            }

            if (mensajes.isNotEmpty() && !vm.asistenteEnviando) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CHIPS_EJEMPLO.forEach { chip ->
                        SuggestionChip(
                            onClick = { vm.enviarMensajeAsistente(chip) },
                            label = { Text(chip) },
                        )
                    }
                }
            }

            vm.asistenteError?.let { mensaje ->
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
                        TextButton(onClick = { vm.limpiarErrorAsistente() }) { Text("OK") }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(8.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                OutlinedTextField(
                    value = texto,
                    onValueChange = {
                        texto = it.take(300)
                        if (vm.asistenteError != null) vm.limpiarErrorAsistente()
                    },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Escribe tu pregunta…") },
                    maxLines = 3,
                    enabled = !vm.asistenteEnviando,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (texto.isNotBlank() && !vm.asistenteEnviando) {
                                vm.enviarMensajeAsistente(texto)
                                texto = ""
                            }
                        },
                    ),
                )
                Spacer(Modifier.width(8.dp))
                FilledIconButton(
                    onClick = {
                        vm.enviarMensajeAsistente(texto)
                        texto = ""
                    },
                    enabled = texto.isNotBlank() && !vm.asistenteEnviando,
                ) {
                    if (vm.asistenteEnviando) {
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
        }
    }
}

@Composable
private fun BienvenidaAsistente(onChip: (String) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(72.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(36.dp))
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("¿En qué te ayudo?", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Puedo recomendarte según tu presupuesto y tiempo, explicarte el menú o cómo pagar.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(18.dp))
        CHIPS_EJEMPLO.forEach { chip ->
            SuggestionChip(
                onClick = { onChip(chip) },
                label = { Text(chip) },
                modifier = Modifier.padding(vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun BurbujaAsistente(
    mensaje: MensajeAsistente,
    onAgregar: (ProductoDto) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (mensaje.esUsuario) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            color = if (mensaje.esUsuario) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            contentColor = if (mensaje.esUsuario) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (mensaje.esUsuario) 16.dp else 4.dp,
                bottomEnd = if (mensaje.esUsuario) 4.dp else 16.dp,
            ),
            modifier = Modifier.widthIn(max = 300.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                if (!mensaje.esUsuario) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "Asistente",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                }
                Text(mensaje.texto, style = MaterialTheme.typography.bodyMedium)

                if (mensaje.productosSugeridos.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    mensaje.productosSugeridos.forEach { producto ->
                        TarjetaSugerida(producto = producto, onAgregar = onAgregar)
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun TarjetaSugerida(producto: ProductoDto, onAgregar: (ProductoDto) -> Unit) {
    val agregados = remember { mutableStateMapOf<Int, Boolean>() }
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(producto.nombre, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = producto.precio.aMoneda(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                if (producto.empaquetado) {
                    Text(
                        text = "Para llevar",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Button(
                onClick = {
                    onAgregar(producto)
                    agregados[producto.id] = true
                },
                enabled = producto.disponible && agregados[producto.id] != true,
                modifier = Modifier.fillMaxWidth().height(38.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
            ) {
                Icon(
                    Icons.Filled.ShoppingCart,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = when {
                        !producto.disponible -> "Agotado"
                        agregados[producto.id] == true -> "Agregado"
                        else -> "Agregar al carrito"
                    },
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun IndicadorEscribiendo() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start,
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 16.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("Escribiendo…", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
