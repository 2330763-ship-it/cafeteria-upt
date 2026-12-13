package comedorapp.push

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Puente entre la notificación tocada (capa Android) y la UI común.
 *
 * `MainActivity` publica el `pedidoId` recibido en el Intent y `MainScreen`
 * lo consume para abrir la pestaña Pedido y refrescar su estado.
 */
object PushRouter {
    private val _pedidoId = MutableStateFlow<Int?>(null)
    val pedidoId: StateFlow<Int?> = _pedidoId.asStateFlow()

    fun abrirPedido(id: Int?) {
        _pedidoId.value = id
    }

    fun consumir() {
        _pedidoId.value = null
    }
}
