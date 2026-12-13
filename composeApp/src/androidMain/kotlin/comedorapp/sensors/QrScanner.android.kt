package comedorapp.sensors

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import comedorapp.platform.AndroidContextHolder

/** Implementación Android de [QrScanner] con el permiso CAMERA. */
object AndroidQrScanner : QrScanner {

    override val soportado: Boolean = true

    override fun permisoConcedido(): Boolean {
        val context = AndroidContextHolder.applicationContext
        return ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
    }

    override fun solicitarPermiso(onResult: (Boolean) -> Unit) {
        if (permisoConcedido()) {
            onResult(true)
            return
        }
        CameraPermissionCoordinator.solicitar(onResult)
    }

    override fun abrirAjustes() {
        val context = AndroidContextHolder.applicationContext
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }
}

actual fun createQrScanner(): QrScanner = AndroidQrScanner

@Composable
actual fun QrCameraPreview(
    activa: Boolean,
    onCodigo: (String) -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    DisposableEffect(activa) {
        var cameraProvider: ProcessCameraProvider? = null
        var analysis: ImageAnalysis? = null
        var scanner: BarcodeScanner? = null
        val executor = ContextCompat.getMainExecutor(context)
        var ultimoCodigo: String? = null
        var procesando = false

        if (activa) {
            val nuevoScanner = BarcodeScanning.getClient(
                BarcodeScannerOptions.Builder()
                    .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                    .build(),
            )
            scanner = nuevoScanner
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                try {
                    val provider = future.get()
                    cameraProvider = provider

                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }

                    val imageAnalysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                    imageAnalysis.setAnalyzer(executor) { proxy ->
                        val mediaImage = proxy.image
                        if (mediaImage == null || procesando) {
                            proxy.close()
                            return@setAnalyzer
                        }
                        val input = InputImage.fromMediaImage(mediaImage, proxy.imageInfo.rotationDegrees)
                        procesando = true
                        nuevoScanner.process(input)
                            .addOnSuccessListener { barcodes ->
                                val codigo = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }?.rawValue
                                if (codigo != null && codigo != ultimoCodigo) {
                                    ultimoCodigo = codigo
                                    onCodigo(codigo)
                                }
                            }
                            .addOnFailureListener { error ->
                                onError(error.message ?: "No se pudo leer el código QR.")
                            }
                            .addOnCompleteListener {
                                procesando = false
                                proxy.close()
                            }
                    }
                    analysis = imageAnalysis

                    provider.unbindAll()
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        imageAnalysis,
                    )
                } catch (e: Exception) {
                    onError("No se pudo iniciar la cámara: ${e.message ?: "error desconocido"}")
                }
            }, executor)
        }

        onDispose {
            runCatching { cameraProvider?.unbindAll() }
            runCatching { analysis?.clearAnalyzer() }
            runCatching { scanner?.close() }
        }
    }

    AndroidView(factory = { previewView }, modifier = modifier)
}
