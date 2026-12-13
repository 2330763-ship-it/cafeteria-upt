package comedorapp.sensors

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** En Desktop no hay cámara: la app funciona solo con el código manual. */
private object DesktopQrScanner : QrScanner {
    override val soportado: Boolean = false
    override fun permisoConcedido(): Boolean = false
    override fun solicitarPermiso(onResult: (Boolean) -> Unit) = onResult(false)
    override fun abrirAjustes() = Unit
}

actual fun createQrScanner(): QrScanner = DesktopQrScanner

@Composable
actual fun QrCameraPreview(
    activa: Boolean,
    onCodigo: (String) -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier,
) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            shape = MaterialTheme.shapes.medium,
        ) {
            Text(
                text = "El escáner con cámara solo está disponible en la app Android. Usa el código manual.",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(24.dp),
            )
        }
    }
}
