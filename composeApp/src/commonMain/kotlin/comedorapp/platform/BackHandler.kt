package comedorapp.platform

import androidx.compose.runtime.Composable

/** Maneja el botón/gesto Atrás del sistema (Android); en Desktop es inerte. */
@Composable
expect fun PlatformBackHandler(enabled: Boolean = true, onBack: () -> Unit)
