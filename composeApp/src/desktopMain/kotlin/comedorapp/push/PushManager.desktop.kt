package comedorapp.push

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Desktop no recibe notificaciones push: implementación inerte. */
private object DesktopPushManager : PushManager {
    override val token: StateFlow<String?> = MutableStateFlow(null)
    override val soportado: Boolean = false

    override fun permisoConcedido(): Boolean = false
    override fun solicitarPermiso(onResult: (Boolean) -> Unit) = onResult(false)
    override suspend fun obtenerToken(): String? = null
    override suspend fun eliminarToken() = Unit
    override fun setNotificacionesActivas(activas: Boolean) = Unit
}

actual fun createPushManager(): PushManager = DesktopPushManager
