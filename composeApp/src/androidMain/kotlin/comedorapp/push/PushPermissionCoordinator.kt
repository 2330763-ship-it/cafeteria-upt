package comedorapp.push

/**
 * Coordina la solicitud del permiso POST_NOTIFICATIONS con la Activity.
 *
 * El `MainActivity` registra el launcher de permisos y notifica el resultado;
 * así la lógica común (`PushManager.solicitarPermiso`) no depende de Android.
 */
object PushPermissionCoordinator {

    private var lanzarSolicitud: (() -> Unit)? = null
    private var alResultado: ((Boolean) -> Unit)? = null

    fun registrarLauncher(launcher: () -> Unit) {
        lanzarSolicitud = launcher
    }

    fun solicitar(onResult: (Boolean) -> Unit) {
        val launcher = lanzarSolicitud
        if (launcher == null) {
            onResult(false)
            return
        }
        alResultado = onResult
        launcher()
    }

    fun notificarResultado(concedido: Boolean) {
        val callback = alResultado
        alResultado = null
        callback?.invoke(concedido)
    }
}
