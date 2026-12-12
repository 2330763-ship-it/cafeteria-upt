package comedorapp.ui.components

import androidx.compose.ui.graphics.ImageBitmap

expect fun generateQrBitmap(content: String, size: Int = 512): ImageBitmap?
