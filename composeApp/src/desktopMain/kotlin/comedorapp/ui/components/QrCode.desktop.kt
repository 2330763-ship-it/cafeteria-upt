package comedorapp.ui.components

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo

actual fun generateQrBitmap(content: String, size: Int): ImageBitmap? = runCatching {
    val bits = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size)
    val bytes = ByteArray(size * size * 4)
    for (y in 0 until size) {
        for (x in 0 until size) {
            val i = (y * size + x) * 4
            val black = bits[x, y]
            val v: Byte = if (black) 0x00 else 0xFF.toByte()
            bytes[i] = v
            bytes[i + 1] = v
            bytes[i + 2] = v
            bytes[i + 3] = 0xFF.toByte()
        }
    }
    org.jetbrains.skia.Image.makeRaster(
        ImageInfo(size, size, ColorType.RGBA_8888, ColorAlphaType.PREMUL),
        bytes,
        size * 4,
    ).toComposeImageBitmap()
}.getOrNull()
