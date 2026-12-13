package comedorapp.sensors

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Contrato de plataforma para leer códigos QR del pedido.
 *
 * En Android se respalda con CameraX + ML Kit; en Desktop no hay cámara y
 * [soportado] es `false`.
 */
interface QrScanner {
    /** `true` solo en plataformas con cámara y lector real (Android). */
    val soportado: Boolean

    /** Indica si el usuario ya otorgó el permiso de cámara. */
    fun permisoConcedido(): Boolean

    /** Solicita el permiso del sistema; en Desktop responde `false`. */
    fun solicitarPermiso(onResult: (Boolean) -> Unit)

    /** Abre la pantalla de ajustes de la app (para permisos bloqueados). */
    fun abrirAjustes()
}

expect fun createQrScanner(): QrScanner

/**
 * Vista de cámara que llama a [onCodigo] con el primer QR válido detectado.
 *
 * Si [activa] pasa a `false` la cámara se libera. La pantalla debe invocar
 * `onCodigo` una sola vez por lectura y reiniciar el escaneo cuando lo necesite.
 */
@Composable
expect fun QrCameraPreview(
    activa: Boolean,
    onCodigo: (String) -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier,
)
