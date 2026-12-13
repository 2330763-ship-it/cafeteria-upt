package comedorapp.ui.empleado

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import comedorapp.models.aMoneda
import comedorapp.sensors.QrCameraPreview
import comedorapp.ui.ComedorViewModel
import comedorapp.ui.components.EstadoBadge

/** Escáner QR del empleado: cámara con ML Kit y entrada manual como respaldo. */
@Composable
fun EscannerQrScreen(
    vm: ComedorViewModel,
    modifier: Modifier = Modifier,
) {
    var manual by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        vm.actualizarPermisosSensores()
        vm.limpiarResultadoEscaneo()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = "Escanea el código QR del estudiante para marcar su pedido como entregado.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (vm.qrScanner.soportado) {
            if (vm.camaraPermisoConcedido) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                        .clip(RoundedCornerShape(16.dp)),
                ) {
                    QrCameraPreview(
                        activa = !vm.escaneoLoading && vm.escaneoPedido == null,
                        onCodigo = { vm.procesarCodigoQr(it) },
                        onError = { vm.errorCamara(it) },
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (vm.escaneoLoading) {
                        Surface(
                            color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.onPrimary)
                            }
                        }
                    }
                }
            } else {
                PermisoCamaraCard(vm = vm)
            }
        } else {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "La cámara solo está disponible en la app Android. Ingresa el código manualmente.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(14.dp),
                    textAlign = TextAlign.Center,
                )
            }
        }

        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Código manual", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Si la cámara no funciona, escribe el código que aparece bajo el QR del estudiante.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = manual,
                    onValueChange = { manual = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Código (PED-…)") },
                    singleLine = true,
                )
                Button(
                    onClick = { vm.procesarCodigoQr(manual) },
                    enabled = manual.isNotBlank() && !vm.escaneoLoading,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(if (vm.escaneoLoading) "Validando…" else "Validar código")
                }
            }
        }

        vm.escaneoError?.let { mensaje ->
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.ErrorOutline, contentDescription = null, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.size(10.dp))
                    Text(mensaje, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = { vm.limpiarResultadoEscaneo() }) { Text("OK") }
                }
            }
        }

        vm.escaneoMensaje?.let { mensaje ->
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
                    Spacer(Modifier.size(10.dp))
                    Text(mensaje, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                }
            }
        }

        vm.escaneoPedido?.let { pedido ->
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Pedido #${pedido.id}",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                        EstadoBadge(pedido.estado)
                    }
                    pedido.nombreUsuario?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium)
                    }
                    pedido.items.forEach { item ->
                        Text(
                            text = "${item.cantidad}x ${item.nombreProducto}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = pedido.total.aMoneda(),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            OutlinedButton(
                onClick = {
                    vm.limpiarResultadoEscaneo()
                    manual = ""
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Escanear otro código") }
        }
    }

    if (vm.explicacionCamara) {
        AlertDialog(
            onDismissRequest = { vm.descartarExplicacionCamara() },
            icon = { Icon(Icons.Filled.CameraAlt, contentDescription = null) },
            title = { Text("Permiso de cámara") },
            text = {
                Text(
                    "Para leer el QR del pedido necesitamos usar la cámara. " +
                        "Solo se usa mientras esta pantalla está abierta y no se guardan imágenes.",
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.confirmarExplicacionCamara() }) { Text("Permitir") }
            },
            dismissButton = {
                TextButton(onClick = { vm.descartarExplicacionCamara() }) { Text("Ahora no") }
            },
        )
    }
}

@Composable
private fun PermisoCamaraCard(vm: ComedorViewModel) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(24.dp))
                Spacer(Modifier.size(10.dp))
                Text("Cámara desactivada", style = MaterialTheme.typography.titleMedium)
            }
            Text(
                text = if (vm.permisoCamaraBloqueado) {
                    "El permiso de cámara está bloqueado. Actívalo desde los ajustes de Android para escanear QR."
                } else {
                    "Concede el permiso de cámara para escanear el QR del pedido."
                },
                style = MaterialTheme.typography.bodySmall,
            )
            if (vm.permisoCamaraBloqueado) {
                OutlinedButton(onClick = { vm.abrirAjustesCamara() }) { Text("Abrir ajustes") }
            } else {
                OutlinedButton(onClick = { vm.solicitarPermisoCamara() }) { Text("Permitir cámara") }
            }
        }
    }
}
