package comedorapp.sensors

/**
 * Coordina la solicitud de permisos de cámara con la Activity.
 *
 * `MainActivity` registra el launcher y notifica el resultado, de forma que la
 * lógica común no depende de Android.
 */
object CameraPermissionCoordinator {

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

/** Igual que [CameraPermissionCoordinator] pero para ACCESS_FINE_LOCATION. */
object LocationPermissionCoordinator {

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
