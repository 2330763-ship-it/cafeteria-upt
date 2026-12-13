package mx.edu.upt.comedorapp

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import comedorapp.push.AndroidPushManager

/**
 * Recibe eventos de Firebase Cloud Messaging.
 *
 * - `onNewToken`: guarda el token; si la app está abierta con sesión, el
 *   ViewModel lo registra en el backend al observar el cambio.
 * - `onMessageReceived`: se usa con la app en primer plano. Con la app en
 *   segundo plano el sistema muestra la notificación usando el canal "Pedidos".
 */
class ComedorFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        AndroidPushManager.actualizarTokenDesdeServicio(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        if (!AndroidPushManager.notificacionesActivasConfiguradas()) return

        val datos = message.data
        val titulo = message.notification?.title?.takeIf { it.isNotBlank() }
            ?: tituloPorTipo(datos["tipo"])
        val cuerpo = message.notification?.body?.takeIf { it.isNotBlank() }
            ?: "Revisa el estado de tu pedido en ComedorApp."
        val pedidoId = datos["pedidoId"]?.toIntOrNull()

        NotificacionesPedidos.mostrar(this, titulo, cuerpo, pedidoId)
    }

    private fun tituloPorTipo(tipo: String?): String = when (tipo) {
        "PEDIDO_CREADO" -> "¿Vas por él?"
        "PEDIDO_CONFIRMADO" -> "Nuevo pedido"
        "PEDIDO_LISTO" -> "Tu pedido está listo"
        "RECORDATORIO_RECOGIDA" -> "Te quedan 5 min para recoger"
        "PEDIDO_NO_RECOGIDO" -> "Pedido no recogido"
        "PEDIDO_CANCELADO" -> "Pedido cancelado"
        "MENSAJE_CHAT" -> "Nuevo mensaje"
        "PRUEBA" -> "Notificación de prueba"
        else -> "ComedorApp"
    }
}
