package comedorapp.platform

import androidx.compose.runtime.Composable

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // Desktop no tiene gesto/botón Atrás del sistema.
}
