package comedorapp.push

import kotlinx.coroutines.flow.StateFlow

/**
 * Contrato de plataforma para notificaciones push.
 *
 * En Android se respalda con Firebase Cloud Messaging; en Desktop es una
 * implementación inerte (la app de escritorio no recibe push).
 */
interface PushManager {
    /** Token FCM actual, o `null` si aún no se obtuvo o la plataforma no lo soporta. */
    val token: StateFlow<String?>

    /** `true` solo en plataformas con push real (Android). */
    val soportado: Boolean

    /** Indica si el usuario ya otorgó el permiso de notificaciones (Android 13+). */
    fun permisoConcedido(): Boolean

    /**
     * Solicita el permiso del sistema. En Android 12 y anteriores se considera
     * concedido automáticamente. En Desktop responde `false`.
     */
    fun solicitarPermiso(onResult: (Boolean) -> Unit)

    /** Obtiene (y persiste) el token actual del servicio de push. */
    suspend fun obtenerToken(): String?

    /** Invalida/elimina el token actual en el proveedor de push. */
    suspend fun eliminarToken()

    /**
     * Refleja la preferencia local de notificaciones para que el servicio de
     * mensajes pueda decidir si muestra una notificación con la app cerrada.
     */
    fun setNotificacionesActivas(activas: Boolean)
}

expect fun createPushManager(): PushManager
