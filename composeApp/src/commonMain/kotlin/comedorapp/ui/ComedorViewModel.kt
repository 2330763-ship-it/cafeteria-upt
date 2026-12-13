package comedorapp.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import comedorapp.data.preferences.UserPreferences
import comedorapp.data.remote.ApiException
import comedorapp.data.repository.ComedorRepository
import comedorapp.data.repository.SyncResult
import comedorapp.models.CartItem
import comedorapp.models.UiState
import comedorapp.models.esActivo
import comedorapp.push.PushManager
import comedorapp.shared.CategoriaDto
import comedorapp.shared.PedidoDto
import comedorapp.shared.PedidoItemRequest
import comedorapp.shared.ProductoDto
import comedorapp.shared.PromocionDto
import comedorapp.shared.UsuarioDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

enum class SessionState { Checking, LoggedOut, LoggedIn }

/**
 * Estado observable de la app.
 *
 * Offline-first: la UI lee siempre desde Room (Flow). Los refrescos consultan la API
 * y actualizan Room. Las escrituras (crear/confirmar/cancelar) requieren conexión.
 */
class ComedorViewModel(
    private val repository: ComedorRepository,
    private val prefs: UserPreferences,
    private val pushManager: PushManager,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    // ===================== SESIÓN =====================
    var session by mutableStateOf(SessionState.Checking)
        private set
    var usuario by mutableStateOf<UsuarioDto?>(null)
        private set
    var authLoading by mutableStateOf(false)
        private set
    var authError by mutableStateOf<String?>(null)
        private set

    // ===================== MENÚ =====================
    var categorias by mutableStateOf<UiState<List<CategoriaDto>>>(UiState.Loading)
        private set
    var promociones by mutableStateOf<UiState<List<PromocionDto>>>(UiState.Loading)
        private set
    var productos by mutableStateOf<UiState<List<ProductoDto>>>(UiState.Loading)
        private set
    var categoriaSeleccionada by mutableStateOf<Int?>(null)
        private set

    // ===================== PEDIDOS =====================
    var pedidos by mutableStateOf<UiState<List<PedidoDto>>>(UiState.Loading)
        private set
    var pedidoActual by mutableStateOf<UiState<PedidoDto?>>(UiState.Loading)
        private set
    var pedidoAccionLoading by mutableStateOf(false)
        private set
    var pedidoError by mutableStateOf<String?>(null)
        private set

    // ===================== CARRITO =====================
    val carrito = mutableStateListOf<CartItem>()
    var creandoPedido by mutableStateOf(false)
        private set
    var carritoError by mutableStateOf<String?>(null)
        private set
    var pedidoRecienCreado by mutableStateOf(false)
        private set

    // ===================== SINCRONIZACIÓN / OFFLINE =====================
    var syncMensaje by mutableStateOf<String?>(null)
        private set

    // ===================== NOTIFICACIONES =====================
    var notificacionesActivas by mutableStateOf(true)
        private set
    var notificacionesSoportadas by mutableStateOf(pushManager.soportado)
        private set
    var notificacionesMensaje by mutableStateOf<String?>(null)
        private set
    var explicacionNotificaciones by mutableStateOf(false)
        private set
    var enviandoNotificacionPrueba by mutableStateOf(false)
        private set

    private var productosJob: Job? = null
    private var pedidosJob: Job? = null
    private var pollingJob: Job? = null
    private var datosObservados = false

    val carritoTotal: Double get() = carrito.sumOf { it.subtotal }
    val carritoCantidadTotal: Int get() = carrito.sumOf { it.cantidad }

    init {
        scope.launch {
            prefs.notificacionesActivas.collectLatest { activa ->
                notificacionesActivas = activa
                pushManager.setNotificacionesActivas(activa)
            }
        }
        // Si FCM renueva el token (onNewToken) y hay sesión activa, se re-registra.
        scope.launch {
            pushManager.token.collectLatest { token ->
                if (!token.isNullOrBlank() && session == SessionState.LoggedIn && notificacionesActivas) {
                    runCatching { repository.registrarDispositivo(token) }
                }
            }
        }
        scope.launch { bootstrap() }
    }

    private suspend fun bootstrap() {
        val token = repository.tokenActual()
        if (token.isNullOrBlank()) {
            session = SessionState.LoggedOut
            return
        }
        // Mostrar datos locales inmediatamente
        observarDatosLocales()
        // Validar/refrescar sesión en red
        when (val r = repository.refrescarUsuario()) {
            is SyncResult.Ok -> {
                session = SessionState.LoggedIn
                syncMensaje = null
                sincronizarPush()
                refrescarTodo()
            }
            is SyncResult.SinConexion -> {
                // Sin conexión pero hay token: permitir uso offline
                session = SessionState.LoggedIn
                syncMensaje = r.mensaje
            }
            is SyncResult.Error -> {
                // Token inválido u otro error de auth
                if (r.mensaje.contains("sesión", ignoreCase = true) || r.mensaje.contains("autentic", ignoreCase = true)) {
                    cerrarSesionLocal()
                    authError = "Tu sesión expiró. Vuelve a iniciar sesión."
                } else {
                    session = SessionState.LoggedIn
                    syncMensaje = r.mensaje
                }
            }
        }
    }

    private fun observarDatosLocales() {
        if (datosObservados) return
        datosObservados = true
        scope.launch {
            repository.observarUsuario().collectLatest { usuario = it }
        }
        scope.launch {
            repository.observarCategorias().collectLatest { list ->
                categorias = UiState.Success(list)
            }
        }
        scope.launch {
            repository.observarPromociones().collectLatest { list ->
                promociones = UiState.Success(list)
            }
        }
        observarProductos(categoriaSeleccionada)
        observarPedidos()
        scope.launch {
            prefs.ultimaCategoria.collectLatest { saved ->
                if (saved != categoriaSeleccionada) {
                    categoriaSeleccionada = saved
                    observarProductos(saved)
                }
            }
        }
    }

    private fun observarProductos(categoriaId: Int?) {
        productosJob?.cancel()
        productosJob = scope.launch {
            repository.observarProductos(categoriaId).collectLatest { list ->
                productos = UiState.Success(list)
            }
        }
    }

    private fun observarPedidos() {
        pedidosJob?.cancel()
        pedidosJob = scope.launch {
            repository.observarPedidos().collectLatest { lista ->
                pedidos = UiState.Success(lista)
                val activo = lista.firstOrNull { it.estado.esActivo() }
                pedidoActual = UiState.Success(activo)
            }
        }
    }

    private suspend fun refrescarTodo() {
        val menu = repository.refrescarMenu()
        val ped = repository.refrescarPedidos()
        syncMensaje = listOf(menu, ped).filterIsInstance<SyncResult.SinConexion>().firstOrNull()?.mensaje
    }

    // ===================== SESIÓN =====================

    fun login(correo: String, password: String) {
        if (authLoading) return
        scope.launch {
            authLoading = true
            authError = null
            try {
                val respuesta = repository.login(correo.trim(), password)
                usuario = respuesta.usuario
                session = SessionState.LoggedIn
                observarDatosLocales()
                sincronizarPush()
                refrescarTodo()
            } catch (e: ApiException) {
                authError = e.message
            } catch (e: Exception) {
                authError = "Ocurrió un error inesperado. Inténtalo de nuevo."
            } finally {
                authLoading = false
            }
        }
    }

    fun registrar(nombre: String, correo: String, password: String) {
        if (authLoading) return
        scope.launch {
            authLoading = true
            authError = null
            try {
                val respuesta = repository.registro(nombre.trim(), correo.trim(), password)
                usuario = respuesta.usuario
                session = SessionState.LoggedIn
                observarDatosLocales()
                sincronizarPush()
                refrescarTodo()
            } catch (e: ApiException) {
                authError = e.message
            } catch (e: Exception) {
                authError = "Ocurrió un error inesperado. Inténtalo de nuevo."
            } finally {
                authLoading = false
            }
        }
    }

    fun cerrarSesion() {
        scope.launch {
            cerrarSesionLocal()
        }
    }

    private suspend fun cerrarSesionLocal() {
        detenerPollingPedido()
        val tokenFcm = runCatching { pushManager.obtenerToken() }.getOrNull()
            ?: pushManager.token.value
        repository.cerrarSesion(tokenFcm)
        usuario = null
        authError = null
        carrito.clear()
        carritoError = null
        pedidoError = null
        pedidoRecienCreado = false
        categoriaSeleccionada = null
        syncMensaje = null
        notificacionesMensaje = null
        explicacionNotificaciones = false
        categorias = UiState.Loading
        promociones = UiState.Loading
        productos = UiState.Loading
        pedidos = UiState.Loading
        pedidoActual = UiState.Loading
        session = SessionState.LoggedOut
    }

    fun limpiarErrorAuth() { authError = null }

    // ===================== NOTIFICACIONES =====================

    private suspend fun sincronizarPush() {
        if (session != SessionState.LoggedIn) return
        if (!notificacionesActivas) return
        if (!pushManager.soportado) return
        if (!pushManager.permisoConcedido()) {
            // Primera vez: explicación breve antes de abrir el diálogo del sistema.
            if (!prefs.permisoNotificacionesSolicitado.first()) {
                explicacionNotificaciones = true
            }
            return
        }
        val token = runCatching { pushManager.obtenerToken() }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: return
        runCatching { repository.registrarDispositivo(token) }
    }

    fun toggleNotificaciones(activo: Boolean) {
        if (notificacionesActivas == activo) return
        scope.launch {
            notificacionesMensaje = null
            prefs.setNotificacionesActivas(activo)
            notificacionesActivas = activo
            if (!activo) {
                val token = runCatching { pushManager.obtenerToken() }.getOrNull()
                    ?: pushManager.token.value
                if (!token.isNullOrBlank()) {
                    runCatching { repository.eliminarDispositivo(token) }
                }
                notificacionesMensaje = "Notificaciones desactivadas en este dispositivo."
                return@launch
            }
            if (pushManager.soportado && !pushManager.permisoConcedido()) {
                if (prefs.permisoNotificacionesSolicitado.first()) {
                    notificacionesMensaje =
                        "El permiso de notificaciones está bloqueado. Actívalo desde los ajustes de Android."
                } else {
                    explicacionNotificaciones = true
                }
                return@launch
            }
            sincronizarPush()
            notificacionesMensaje = "Notificaciones activadas."
        }
    }

    /** El usuario aceptó la explicación breve: se lanza el diálogo del sistema. */
    fun solicitarPermisoNotificaciones() {
        explicacionNotificaciones = false
        if (!pushManager.soportado) return
        scope.launch { prefs.setPermisoNotificacionesSolicitado(true) }
        pushManager.solicitarPermiso { concedido ->
            scope.launch {
                if (concedido) {
                    notificacionesMensaje = "Notificaciones activadas."
                    sincronizarPush()
                } else {
                    prefs.setNotificacionesActivas(false)
                    notificacionesMensaje =
                        "No se concedió el permiso. Puedes activarlo desde los ajustes de Android."
                }
            }
        }
    }

    /** El usuario rechazó la explicación sin abrir el diálogo del sistema. */
    fun descartarExplicacionNotificaciones() {
        explicacionNotificaciones = false
        notificacionesMensaje =
            "Sin permiso de notificaciones no podremos avisarte cuando tu pedido esté listo."
    }

    fun enviarNotificacionPrueba() {
        if (enviandoNotificacionPrueba) return
        scope.launch {
            enviandoNotificacionPrueba = true
            notificacionesMensaje = null
            try {
                val token = runCatching { pushManager.obtenerToken() }.getOrNull()
                if (!token.isNullOrBlank()) {
                    runCatching { repository.registrarDispositivo(token) }
                }
                notificacionesMensaje = repository.enviarNotificacionPrueba()
            } catch (e: ApiException) {
                notificacionesMensaje = e.message
            } catch (e: Exception) {
                notificacionesMensaje = "No se pudo enviar la notificación de prueba."
            } finally {
                enviandoNotificacionPrueba = false
            }
        }
    }

    fun limpiarMensajeNotificaciones() { notificacionesMensaje = null }

    // ===================== MENÚ =====================

    fun cargarMenu() { scope.launch { refrescarTodo() } }
    fun recargarCategorias() { scope.launch { val r = repository.refrescarMenu(); actualizarSync(r) } }
    fun recargarPromociones() { scope.launch { val r = repository.refrescarMenu(); actualizarSync(r) } }
    fun recargarProductos() { scope.launch { val r = repository.refrescarMenu(); actualizarSync(r) } }

    private fun actualizarSync(result: SyncResult) {
        syncMensaje = when (result) {
            is SyncResult.Ok -> null
            is SyncResult.SinConexion -> result.mensaje
            is SyncResult.Error -> result.mensaje
        }
    }

    fun seleccionarCategoria(categoriaId: Int?) {
        categoriaSeleccionada = categoriaId
        observarProductos(categoriaId)
        scope.launch { prefs.setUltimaCategoria(categoriaId) }
    }

    // ===================== PEDIDOS =====================

    fun recargarPedidos() {
        scope.launch {
            val r = repository.refrescarPedidos()
            actualizarSync(r)
        }
    }

    fun confirmarPedido(id: Int) = accionPedido { repository.confirmarPedido(id) }
    fun cancelarPedido(id: Int) = accionPedido { repository.cancelarPedido(id) }

    private fun accionPedido(accion: suspend () -> PedidoDto) {
        if (pedidoAccionLoading) return
        scope.launch {
            pedidoAccionLoading = true
            pedidoError = null
            try {
                accion()
                // Room se actualiza en refrescarPedidos() dentro del repo
            } catch (e: ApiException) {
                pedidoError = if (e.esErrorDeRed) "Necesitas conexión a internet para realizar esta acción." else e.message
            } finally {
                pedidoAccionLoading = false
            }
        }
    }

    fun iniciarPollingPedido() {
        if (pollingJob?.isActive == true) return
        pollingJob = scope.launch {
            while (true) {
                delay(5_000)
                repository.refrescarPedidos()
            }
        }
    }

    fun detenerPollingPedido() {
        pollingJob?.cancel()
        pollingJob = null
    }

    fun limpiarErrorPedido() { pedidoError = null }
    fun consumirPedidoRecienCreado() { pedidoRecienCreado = false }

    // ===================== CARRITO =====================

    fun agregarAlCarrito(producto: ProductoDto, cantidad: Int = 1) {
        carritoError = null
        if (!producto.disponible) {
            carritoError = "${producto.nombre} no está disponible por ahora."
            return
        }
        val indice = carrito.indexOfFirst { it.producto.id == producto.id }
        val actual = if (indice >= 0) carrito[indice].cantidad else 0
        val limite = if (producto.stock > 0) producto.stock else Int.MAX_VALUE
        if (actual >= limite) {
            carritoError = "No hay más stock de ${producto.nombre}."
            return
        }
        val nuevaCantidad = minOf(actual + cantidad, limite)
        if (indice >= 0) {
            carrito[indice] = carrito[indice].copy(cantidad = nuevaCantidad)
        } else {
            carrito.add(CartItem(producto, nuevaCantidad))
        }
    }

    fun cambiarCantidad(productoId: Int, delta: Int) {
        carritoError = null
        val indice = carrito.indexOfFirst { it.producto.id == productoId }
        if (indice < 0) return
        val item = carrito[indice]
        val nuevaCantidad = item.cantidad + delta
        when {
            nuevaCantidad <= 0 -> carrito.removeAt(indice)
            item.producto.stock > 0 && nuevaCantidad > item.producto.stock ->
                carritoError = "No hay más stock de ${item.producto.nombre}."
            else -> carrito[indice] = item.copy(cantidad = nuevaCantidad)
        }
    }

    fun quitarDelCarrito(productoId: Int) {
        carritoError = null
        carrito.removeAll { it.producto.id == productoId }
    }

    fun limpiarErrorCarrito() { carritoError = null }

    fun crearPedido() {
        if (creandoPedido) return
        if (carrito.isEmpty()) {
            carritoError = "Tu carrito está vacío."
            return
        }
        val items = carrito.map { PedidoItemRequest(productoId = it.producto.id, cantidad = it.cantidad) }
        scope.launch {
            creandoPedido = true
            carritoError = null
            try {
                val pedido = repository.crearPedido(items)
                carrito.clear()
                pedidoActual = UiState.Success(pedido)
                pedidoRecienCreado = true
            } catch (e: ApiException) {
                carritoError = if (e.esErrorDeRed) "Necesitas conexión a internet para realizar tu pedido." else e.message
            } finally {
                creandoPedido = false
            }
        }
    }
}
