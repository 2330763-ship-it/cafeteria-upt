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
import comedorapp.sensors.LocationProvider
import comedorapp.sensors.QrScanner
import comedorapp.sensors.Ubicacion
import comedorapp.sensors.UbicacionResultado
import comedorapp.shared.CategoriaDto
import comedorapp.shared.ChatAsistenteTurno
import comedorapp.shared.ConfigCafeteriaDto
import comedorapp.shared.EstadoPedido
import comedorapp.shared.Geo
import comedorapp.shared.MensajePedidoDto
import comedorapp.shared.PedidoDto
import comedorapp.shared.PedidoItemRequest
import comedorapp.shared.PedidoPromocionRequest
import comedorapp.shared.ProductoDto
import comedorapp.shared.PromocionDto
import comedorapp.shared.ResenasProductoDto
import comedorapp.shared.Rol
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

/** Un mensaje del asistente tal como lo pinta la UI (historial en memoria). */
data class MensajeAsistente(
    val texto: String,
    val esUsuario: Boolean,
    val productosSugeridos: List<ProductoDto> = emptyList(),
)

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
    val qrScanner: QrScanner,
    val locationProvider: LocationProvider,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    // ===================== SESIÓN =====================
    var session by mutableStateOf(SessionState.Checking)
        private set
    var usuario by mutableStateOf<UsuarioDto?>(null)
        private set
    val esEmpleado: Boolean get() = usuario?.rol == Rol.EMPLEADO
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

    // ===================== RESEÑAS =====================
    var resenasProducto by mutableStateOf<ResenasProductoDto?>(null)
        private set
    var resenasCargando by mutableStateOf(false)
        private set
    var resenasError by mutableStateOf<String?>(null)
        private set
    var resenaEnviando by mutableStateOf(false)
        private set
    var resenaMensaje by mutableStateOf<String?>(null)
        private set
    private var resenasProductoActual: Int? = null

    // ===================== PEDIDOS =====================
    var pedidos by mutableStateOf<UiState<List<PedidoDto>>>(UiState.Loading)
        private set
    var pedidoActual by mutableStateOf<UiState<PedidoDto?>>(UiState.Loading)
        private set
    var pedidoAccionLoading by mutableStateOf(false)
        private set
    var pedidoError by mutableStateOf<String?>(null)
        private set

    // ===================== CHAT DEL PEDIDO =====================
    /** Pedido cuyo chat está abierto (overlay). Null cuando el chat está cerrado. */
    var chatPedido by mutableStateOf<PedidoDto?>(null)
        private set
    var mensajesChat by mutableStateOf<List<MensajePedidoDto>>(emptyList())
        private set
    var chatCargando by mutableStateOf(false)
        private set
    var chatError by mutableStateOf<String?>(null)
        private set
    var chatEnviando by mutableStateOf(false)
        private set
    /** Texto optimista mientras el servidor confirma el envío. */
    var mensajePendienteChat by mutableStateOf<String?>(null)
        private set

    /** El chat solo permite escribir mientras el pedido está activo. */
    val chatPuedeEscribir: Boolean get() = chatPedido?.estado?.esActivo() == true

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

    // ===================== LLEGADA / UBICACIÓN =====================
    var configCafeteria by mutableStateOf<ConfigCafeteriaDto?>(null)
        private set
    var miUbicacion by mutableStateOf<Ubicacion?>(null)
        private set
    var ubicacionLoading by mutableStateOf(false)
        private set
    var llegadaEnviando by mutableStateOf(false)
        private set
    var llegadaError by mutableStateOf<String?>(null)
        private set
    var llegadaMensaje by mutableStateOf<String?>(null)
        private set
    var explicacionUbicacion by mutableStateOf(false)
        private set
    var permisoUbicacionBloqueado by mutableStateOf(false)
        private set
    var ubicacionPermisoConcedido by mutableStateOf(locationProvider.permisoConcedido())
        private set
    private var llegadaPendientePedidoId: Int? = null

    /** Distancia aproximada a la cafetería (solo informativa; el servidor valida). */
    val distanciaCafeteriaMetros: Double?
        get() {
            val config = configCafeteria ?: return null
            val ubicacion = miUbicacion ?: return null
            return Geo.distanciaMetros(
                config.latitud,
                config.longitud,
                ubicacion.latitud,
                ubicacion.longitud,
            )
        }

    // ===================== EMPLEADO =====================
    var empleadoPedidos by mutableStateOf<UiState<List<PedidoDto>>>(UiState.Loading)
        private set
    var empleadoFiltro by mutableStateOf(EstadoPedido.EN_PREPARACION)
        private set
    var empleadoDetalle by mutableStateOf<PedidoDto?>(null)
        private set
    var empleadoAccionLoading by mutableStateOf(false)
        private set
    var empleadoError by mutableStateOf<String?>(null)
        private set
    var empleadoMensaje by mutableStateOf<String?>(null)
        private set

    // ===================== ESCÁNER QR =====================
    var escaneoLoading by mutableStateOf(false)
        private set
    var escaneoMensaje by mutableStateOf<String?>(null)
        private set
    var escaneoError by mutableStateOf<String?>(null)
        private set
    var escaneoPedido by mutableStateOf<PedidoDto?>(null)
        private set
    var camaraPermisoConcedido by mutableStateOf(qrScanner.permisoConcedido())
        private set
    var explicacionCamara by mutableStateOf(false)
        private set
    var permisoCamaraBloqueado by mutableStateOf(false)
        private set

    private var productosJob: Job? = null
    private var pedidosJob: Job? = null
    private var pollingJob: Job? = null
    private var chatPollingJob: Job? = null
    private var empleadoPollingJob: Job? = null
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
        cargarConfigCafeteria()
    }

    private suspend fun cargarConfigCafeteria() {
        runCatching { configCafeteria = repository.configCafeteria() }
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
        detenerPollingEmpleado()
        cerrarChat()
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
        resenasProducto = null
        resenasProductoActual = null
        resenasCargando = false
        resenasError = null
        resenaEnviando = false
        resenaMensaje = null
        asistenteAbierto = false
        mensajesAsistente = emptyList()
        asistenteEnviando = false
        asistenteError = null
        syncMensaje = null
        notificacionesMensaje = null
        explicacionNotificaciones = false
        categorias = UiState.Loading
        promociones = UiState.Loading
        productos = UiState.Loading
        pedidos = UiState.Loading
        pedidoActual = UiState.Loading
        miUbicacion = null
        llegadaError = null
        llegadaMensaje = null
        explicacionUbicacion = false
        permisoUbicacionBloqueado = false
        empleadoPedidos = UiState.Loading
        empleadoDetalle = null
        empleadoError = null
        empleadoMensaje = null
        escaneoMensaje = null
        escaneoError = null
        escaneoPedido = null
        explicacionCamara = false
        permisoCamaraBloqueado = false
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

    // ===================== RESEÑAS =====================

    fun cargarResenas(productoId: Int) {
        if (resenasProductoActual != productoId) {
            resenasProductoActual = productoId
            resenasProducto = null
            resenasError = null
            resenaMensaje = null
        }
        scope.launch {
            resenasCargando = true
            resenasError = null
            try {
                resenasProducto = repository.resenasProducto(productoId)
            } catch (e: ApiException) {
                resenasError = if (e.esErrorDeRed) {
                    "Necesitas conexión a internet para ver las reseñas."
                } else {
                    e.message
                }
            } catch (e: Exception) {
                resenasError = "No se pudieron cargar las reseñas."
            } finally {
                resenasCargando = false
            }
        }
    }

    fun enviarResena(productoId: Int, calificacion: Int, comentario: String) {
        if (resenaEnviando) return
        if (calificacion !in 1..5) {
            resenasError = "Elige de 1 a 5 estrellas."
            return
        }
        val limpio = comentario.trim()
        if (limpio.length > 300) {
            resenasError = "El comentario no puede superar los 300 caracteres."
            return
        }
        scope.launch {
            resenaEnviando = true
            resenasError = null
            resenaMensaje = null
            try {
                resenasProducto = repository.crearResena(productoId, calificacion, limpio)
                resenaMensaje = "¡Gracias! Tu reseña quedó guardada."
                // Refresca el promedio que muestra el menú y el detalle.
                repository.refrescarMenu()
            } catch (e: ApiException) {
                resenasError = if (e.esErrorDeRed) {
                    "Necesitas conexión a internet para enviar tu reseña."
                } else {
                    e.message
                }
            } catch (e: Exception) {
                resenasError = "No se pudo guardar tu reseña."
            } finally {
                resenaEnviando = false
            }
        }
    }

    fun limpiarMensajeResena() {
        resenasError = null
        resenaMensaje = null
    }

    // ===================== ASISTENTE DE IA =====================

    var asistenteAbierto by mutableStateOf(false)
        private set
    var mensajesAsistente by mutableStateOf<List<MensajeAsistente>>(emptyList())
        private set
    var asistenteEnviando by mutableStateOf(false)
        private set
    var asistenteError by mutableStateOf<String?>(null)
        private set

    fun abrirAsistente() {
        asistenteAbierto = true
        asistenteError = null
    }

    fun cerrarAsistente() {
        asistenteAbierto = false
        asistenteError = null
    }

    fun limpiarErrorAsistente() { asistenteError = null }

    /**
     * Envía una pregunta al asistente. El historial vive solo en memoria y se
     * mandan como máximo los últimos 6 turnos (el servidor vuelve a recortarlos).
     */
    fun enviarMensajeAsistente(texto: String) {
        if (asistenteEnviando) return
        val limpio = texto.trim()
        when {
            limpio.isEmpty() -> {
                asistenteError = "Escribe tu pregunta."
                return
            }
            limpio.length > 300 -> {
                asistenteError = "La pregunta no puede superar los 300 caracteres."
                return
            }
        }
        val historial = mensajesAsistente
            .takeLast(6)
            .map {
                ChatAsistenteTurno(
                    rol = if (it.esUsuario) "usuario" else "asistente",
                    contenido = it.texto,
                )
            }
        mensajesAsistente = mensajesAsistente + MensajeAsistente(texto = limpio, esUsuario = true)

        scope.launch {
            asistenteEnviando = true
            asistenteError = null
            try {
                val respuesta = repository.asistenteChat(limpio, historial)
                mensajesAsistente = mensajesAsistente + MensajeAsistente(
                    texto = respuesta.respuesta,
                    esUsuario = false,
                    productosSugeridos = respuesta.productosSugeridos,
                )
            } catch (e: ApiException) {
                asistenteError = when {
                    e.esErrorDeRed -> "Sin conexión. El asistente necesita internet para responder."
                    e.status == 429 -> "Hiciste muchas preguntas seguidas. Espera un momento."
                    e.status == 503 -> e.message ?: "El asistente no está disponible por ahora."
                    else -> e.message ?: "No se pudo obtener respuesta del asistente."
                }
            } catch (e: Exception) {
                asistenteError = "No se pudo obtener respuesta del asistente."
            } finally {
                asistenteEnviando = false
            }
        }
    }

    fun agregarSugeridoAlCarrito(producto: ProductoDto) {
        agregarAlCarrito(producto)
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
                val actualizado = accion()
                if (chatPedido?.id == actualizado.id) chatPedido = actualizado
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

    // ===================== CHAT DEL PEDIDO =====================

    /** Abre el chat del pedido y empieza a consultar mensajes cada 4 segundos. */
    fun abrirChat(pedido: PedidoDto) {
        chatPollingJob?.cancel()
        chatPedido = pedido
        mensajesChat = emptyList()
        chatError = null
        mensajePendienteChat = null
        chatCargando = true
        chatPollingJob = scope.launch {
            cargarMensajesChat(esInicial = true)
            while (true) {
                delay(4_000)
                cargarMensajesChat(esInicial = false)
            }
        }
    }

    fun reintentarChat() {
        scope.launch { cargarMensajesChat(esInicial = true) }
    }

    private suspend fun cargarMensajesChat(esInicial: Boolean) {
        val pedido = chatPedido ?: return
        if (esInicial) chatCargando = true
        try {
            val lista = repository.mensajesPedido(pedido.id)
            if (chatPedido?.id == pedido.id) {
                mensajesChat = lista
                chatError = null
            }
            if (esInicial) {
                // El servidor marcó los mensajes como leídos: actualizamos el contador.
                if (esEmpleado) refrescarPedidosEmpleado(silencioso = true) else repository.refrescarPedidos()
            }
        } catch (e: ApiException) {
            if (chatPedido?.id == pedido.id) {
                chatError = if (e.esErrorDeRed) {
                    "Necesitas conexión a internet para ver el chat."
                } else {
                    e.message
                }
            }
        } catch (e: Exception) {
            if (chatPedido?.id == pedido.id) chatError = "No se pudo cargar el chat."
        } finally {
            if (esInicial) chatCargando = false
        }
    }

    fun enviarMensajeChat(texto: String) {
        val pedido = chatPedido ?: return
        if (chatEnviando) return
        val limpio = texto.trim()
        when {
            limpio.isEmpty() -> {
                chatError = "Escribe un mensaje."
                return
            }
            limpio.length > 300 -> {
                chatError = "El mensaje no puede superar los 300 caracteres."
                return
            }
        }
        scope.launch {
            chatEnviando = true
            chatError = null
            mensajePendienteChat = limpio
            try {
                val mensaje = repository.enviarMensajePedido(pedido.id, limpio)
                if (chatPedido?.id == pedido.id) {
                    if (mensajesChat.none { it.id == mensaje.id }) mensajesChat = mensajesChat + mensaje
                    mensajePendienteChat = null
                }
            } catch (e: ApiException) {
                if (chatPedido?.id == pedido.id) {
                    chatError = if (e.esErrorDeRed) {
                        "Necesitas conexión a internet para enviar mensajes."
                    } else {
                        e.message
                    }
                    mensajePendienteChat = null
                }
            } catch (e: Exception) {
                if (chatPedido?.id == pedido.id) {
                    chatError = "No se pudo enviar el mensaje."
                    mensajePendienteChat = null
                }
            } finally {
                chatEnviando = false
            }
        }
    }

    fun cerrarChat() {
        chatPollingJob?.cancel()
        chatPollingJob = null
        chatPedido = null
        mensajesChat = emptyList()
        chatCargando = false
        chatError = null
        chatEnviando = false
        mensajePendienteChat = null
    }

    fun limpiarErrorChat() { chatError = null }

    // ===================== CARRITO =====================

    fun agregarAlCarrito(producto: ProductoDto, cantidad: Int = 1) {
        carritoError = null
        if (!producto.disponible) {
            carritoError = "${producto.nombre} no está disponible por ahora."
            return
        }
        val indice = carrito.indexOfFirst { it.producto?.id == producto.id }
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
            carrito.add(CartItem(producto = producto, cantidad = nuevaCantidad))
        }
    }

    /** Valida vigencia, componentes y stock, y agrega (o suma) un combo al carrito. */
    fun agregarPromocionAlCarrito(promocion: PromocionDto, cantidad: Int = 1): Boolean {
        carritoError = null
        if (!promocion.activa) {
            carritoError = "La promoción '${promocion.titulo}' no está activa."
            return false
        }
        promocion.vigenteHasta?.let { iso ->
            val fin = runCatching { kotlinx.datetime.Instant.parse(iso) }.getOrNull()
            if (fin != null && fin <= kotlinx.datetime.Clock.System.now()) {
                carritoError = "La promoción '${promocion.titulo}' está vencida."
                return false
            }
        }
        if (promocion.componentes.isEmpty()) {
            carritoError = "La promoción '${promocion.titulo}' no tiene productos configurados."
            return false
        }
        val indice = carrito.indexOfFirst { it.promocion?.id == promocion.id }
        val actual = if (indice >= 0) carrito[indice].cantidad else 0
        val nuevaCantidad = actual + cantidad
        promocion.componentes.forEach { componente ->
            if (!componente.disponible) {
                carritoError = "${componente.nombreProducto} no está disponible por ahora."
                return false
            }
            if (componente.stock > 0) {
                val necesaria = componente.cantidad * nuevaCantidad
                if (necesaria > componente.stock) {
                    carritoError = "No hay stock suficiente de ${componente.nombreProducto} para la promoción."
                    return false
                }
            }
        }
        if (indice >= 0) {
            carrito[indice] = carrito[indice].copy(cantidad = nuevaCantidad)
        } else {
            carrito.add(CartItem(promocion = promocion, cantidad = nuevaCantidad))
        }
        return true
    }

    fun cambiarCantidad(productoId: Int, delta: Int) {
        carritoError = null
        val indice = carrito.indexOfFirst { it.producto?.id == productoId }
        if (indice < 0) return
        val item = carrito[indice]
        val producto = item.producto ?: return
        val nuevaCantidad = item.cantidad + delta
        when {
            nuevaCantidad <= 0 -> carrito.removeAt(indice)
            producto.stock > 0 && nuevaCantidad > producto.stock ->
                carritoError = "No hay más stock de ${producto.nombre}."
            else -> carrito[indice] = item.copy(cantidad = nuevaCantidad)
        }
    }

    fun cambiarCantidadPromocion(promocionId: Int, delta: Int) {
        carritoError = null
        val indice = carrito.indexOfFirst { it.promocion?.id == promocionId }
        if (indice < 0) return
        val item = carrito[indice]
        val promo = item.promocion ?: return
        val nuevaCantidad = item.cantidad + delta
        if (nuevaCantidad <= 0) {
            carrito.removeAt(indice)
            return
        }
        promo.componentes.forEach { componente ->
            if (componente.stock > 0 && componente.cantidad * nuevaCantidad > componente.stock) {
                carritoError = "No hay stock suficiente de ${componente.nombreProducto} para la promoción."
                return
            }
        }
        carrito[indice] = item.copy(cantidad = nuevaCantidad)
    }

    fun quitarDelCarrito(productoId: Int) {
        carritoError = null
        carrito.removeAll { it.producto?.id == productoId }
    }

    fun quitarPromocionDelCarrito(promocionId: Int) {
        carritoError = null
        carrito.removeAll { it.promocion?.id == promocionId }
    }

    fun limpiarErrorCarrito() { carritoError = null }

    fun crearPedido() {
        if (creandoPedido) return
        if (carrito.isEmpty()) {
            carritoError = "Tu carrito está vacío."
            return
        }
        val items = carrito.mapNotNull { item ->
            item.producto?.let { PedidoItemRequest(productoId = it.id, cantidad = item.cantidad) }
        }
        val promociones = carrito.mapNotNull { item ->
            item.promocion?.let { PedidoPromocionRequest(promocionId = it.id, cantidad = item.cantidad) }
        }
        scope.launch {
            creandoPedido = true
            carritoError = null
            try {
                val pedido = repository.crearPedido(items, promociones = promociones)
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

    // ===================== LLEGADA / UBICACIÓN =====================

    /** Revisa los permisos actuales (por si el usuario volvió de los ajustes). */
    fun actualizarPermisosSensores() {
        camaraPermisoConcedido = qrScanner.permisoConcedido()
        ubicacionPermisoConcedido = locationProvider.permisoConcedido()
    }

    fun marcarLlegue(pedidoId: Int) {
        if (llegadaEnviando || ubicacionLoading) return
        scope.launch {
            llegadaError = null
            llegadaMensaje = null
            if (!locationProvider.soportado) {
                llegadaError = "La ubicación GPS solo está disponible en la app Android."
                return@launch
            }
            if (!locationProvider.permisoConcedido()) {
                llegadaPendientePedidoId = pedidoId
                if (prefs.permisoUbicacionSolicitado.first()) {
                    permisoUbicacionBloqueado = true
                    llegadaError = "El permiso de ubicación está bloqueado. Actívalo desde los ajustes de Android."
                } else {
                    explicacionUbicacion = true
                }
                return@launch
            }
            enviarLlegadaConUbicacion(pedidoId)
        }
    }

    /** El usuario aceptó la explicación breve: se lanza el diálogo del sistema. */
    fun solicitarPermisoUbicacion() {
        explicacionUbicacion = false
        scope.launch { prefs.setPermisoUbicacionSolicitado(true) }
        locationProvider.solicitarPermiso { _ ->
            scope.launch {
                // En Android el usuario puede conceder solo ubicación aproximada;
                // comprobamos el permiso real en lugar de confiar en el callback.
                val concedido = locationProvider.permisoConcedido()
                ubicacionPermisoConcedido = concedido
                if (concedido) {
                    permisoUbicacionBloqueado = false
                    llegadaPendientePedidoId?.let { enviarLlegadaConUbicacion(it) }
                } else {
                    permisoUbicacionBloqueado = true
                    llegadaError = "Sin permiso de ubicación no podemos validar que estás en la cafetería."
                }
            }
        }
    }

    fun descartarExplicacionUbicacion() {
        explicacionUbicacion = false
        llegadaError = "Sin permiso de ubicación no podemos validar que estás en la cafetería."
    }

    fun abrirAjustesUbicacion() {
        if (locationProvider.permisoConcedido()) {
            locationProvider.abrirAjustesUbicacion()
        } else {
            locationProvider.abrirAjustes()
        }
    }

    private suspend fun enviarLlegadaConUbicacion(pedidoId: Int) {
        llegadaEnviando = true
        llegadaError = null
        try {
            if (!locationProvider.ubicacionHabilitada()) {
                llegadaError = "La ubicación del dispositivo está desactivada. Actívala e inténtalo de nuevo."
                return
            }
            ubicacionLoading = true
            when (val resultado = locationProvider.obtenerUbicacionActual()) {
                is UbicacionResultado.Ok -> {
                    miUbicacion = resultado.ubicacion
                    repository.marcarLlegue(
                        pedidoId,
                        resultado.ubicacion.latitud,
                        resultado.ubicacion.longitud,
                    )
                    llegadaMensaje = "Llegada registrada. El empleado ya sabe que estás en la cafetería."
                    llegadaPendientePedidoId = null
                }

                is UbicacionResultado.Error -> llegadaError = resultado.mensaje
            }
        } catch (e: ApiException) {
            llegadaError = if (e.esErrorDeRed) {
                "Necesitas conexión a internet para registrar tu llegada."
            } else {
                e.message
            }
        } catch (e: Exception) {
            llegadaError = "No se pudo registrar tu llegada. Inténtalo de nuevo."
        } finally {
            ubicacionLoading = false
            llegadaEnviando = false
        }
    }

    fun limpiarMensajeLlegada() {
        llegadaError = null
        llegadaMensaje = null
    }

    // ===================== EMPLEADO =====================

    fun cargarPedidosEmpleado() {
        scope.launch { refrescarPedidosEmpleado(silencioso = false) }
    }

    private suspend fun refrescarPedidosEmpleado(silencioso: Boolean) {
        if (!silencioso && empleadoPedidos !is UiState.Success) {
            empleadoPedidos = UiState.Loading
        }
        try {
            val lista = repository.pedidosEmpleado(empleadoFiltro)
            empleadoPedidos = UiState.Success(lista)
            empleadoError = null
        } catch (e: ApiException) {
            val mensaje = if (e.esErrorDeRed) {
                "Necesitas conexión a internet para ver los pedidos."
            } else {
                e.message
            }
            if (empleadoPedidos is UiState.Success) {
                empleadoError = mensaje
            } else {
                empleadoPedidos = UiState.Failure(mensaje)
            }
        } catch (e: Exception) {
            val mensaje = "No se pudieron cargar los pedidos."
            if (empleadoPedidos is UiState.Success) empleadoError = mensaje
            else empleadoPedidos = UiState.Failure(mensaje)
        }
    }

    fun seleccionarFiltroEmpleado(estado: EstadoPedido) {
        if (empleadoFiltro == estado) return
        empleadoFiltro = estado
        empleadoPedidos = UiState.Loading
        cargarPedidosEmpleado()
    }

    fun iniciarPollingEmpleado() {
        if (empleadoPollingJob?.isActive == true) return
        empleadoPollingJob = scope.launch {
            refrescarPedidosEmpleado(silencioso = false)
            while (true) {
                delay(10_000)
                refrescarPedidosEmpleado(silencioso = true)
            }
        }
    }

    fun detenerPollingEmpleado() {
        empleadoPollingJob?.cancel()
        empleadoPollingJob = null
    }

    fun seleccionarPedidoEmpleado(pedido: PedidoDto?) {
        empleadoDetalle = pedido
    }

    /** Abre el pedido de una notificación push del empleado. */
    fun abrirPedidoEmpleado(pedidoId: Int) {
        scope.launch {
            try {
                empleadoDetalle = repository.obtenerPedido(pedidoId)
            } catch (e: ApiException) {
                empleadoError = if (e.esErrorDeRed) {
                    "Necesitas conexión a internet para abrir el pedido."
                } else {
                    e.message
                }
            }
        }
    }

    fun cambiarEstadoEmpleado(pedidoId: Int, nuevoEstado: EstadoPedido) {
        if (empleadoAccionLoading) return
        scope.launch {
            empleadoAccionLoading = true
            empleadoError = null
            empleadoMensaje = null
            try {
                val actualizado = repository.cambiarEstadoEmpleado(pedidoId, nuevoEstado)
                empleadoDetalle = actualizado
                if (chatPedido?.id == pedidoId) chatPedido = actualizado
                empleadoMensaje = mensajeEstado(nuevoEstado)
                refrescarPedidosEmpleado(silencioso = true)
            } catch (e: ApiException) {
                empleadoError = if (e.esErrorDeRed) {
                    "Necesitas conexión a internet para cambiar el estado del pedido."
                } else {
                    e.message
                }
            } catch (e: Exception) {
                empleadoError = "No se pudo actualizar el pedido."
            } finally {
                empleadoAccionLoading = false
            }
        }
    }

    fun limpiarMensajeEmpleado() {
        empleadoError = null
        empleadoMensaje = null
    }

    private fun mensajeEstado(estado: EstadoPedido): String = when (estado) {
        EstadoPedido.EN_PREPARACION -> "Pedido marcado en preparación."
        EstadoPedido.LISTO -> "Pedido listo para recoger."
        EstadoPedido.ENTREGADO -> "Pedido entregado."
        EstadoPedido.NO_RECOGIDO -> "Pedido marcado como no recogido."
        EstadoPedido.CANCELADO -> "Pedido cancelado."
        EstadoPedido.PENDIENTE_CONFIRMACION -> "Pedido pendiente de confirmación."
    }

    // ===================== ESCÁNER QR =====================

    fun solicitarPermisoCamara() {
        scope.launch {
            if (qrScanner.permisoConcedido()) {
                camaraPermisoConcedido = true
                permisoCamaraBloqueado = false
                return@launch
            }
            if (prefs.permisoCamaraSolicitado.first()) {
                permisoCamaraBloqueado = true
                explicacionCamara = false
            } else {
                explicacionCamara = true
            }
        }
    }

    /** El usuario aceptó la explicación breve: se lanza el diálogo del sistema. */
    fun confirmarExplicacionCamara() {
        explicacionCamara = false
        scope.launch { prefs.setPermisoCamaraSolicitado(true) }
        qrScanner.solicitarPermiso { _ ->
            scope.launch {
                val concedido = qrScanner.permisoConcedido()
                camaraPermisoConcedido = concedido
                permisoCamaraBloqueado = !concedido
                if (!concedido) {
                    escaneoError = "Sin permiso de cámara puedes ingresar el código manualmente."
                }
            }
        }
    }

    fun descartarExplicacionCamara() {
        explicacionCamara = false
        escaneoError = "Sin permiso de cámara puedes ingresar el código manualmente."
    }

    fun abrirAjustesCamara() {
        qrScanner.abrirAjustes()
    }

    /** Procesa un código leído por la cámara o escrito a mano. */
    fun procesarCodigoQr(codigo: String) {
        val limpio = codigo.trim()
        if (limpio.isEmpty()) return
        if (!limpio.startsWith("PED-")) {
            escaneoPedido = null
            escaneoMensaje = null
            escaneoError = "Este código no pertenece a ComedorApp. Debe empezar con PED-."
            return
        }
        if (escaneoLoading) return
        scope.launch {
            escaneoLoading = true
            escaneoError = null
            escaneoMensaje = null
            escaneoPedido = null
            try {
                val pedido = repository.validarQr(limpio)
                escaneoPedido = pedido
                escaneoMensaje = "Pedido #${pedido.id} entregado correctamente."
                refrescarPedidosEmpleado(silencioso = true)
            } catch (e: ApiException) {
                escaneoError = when {
                    e.esErrorDeRed -> "Necesitas conexión a internet para validar el QR."
                    e.codigo == "ALREADY_DELIVERED" -> "Ese pedido ya fue entregado."
                    e.codigo == "QR_NOT_FOUND" -> "No se encontró un pedido con ese código QR."
                    else -> e.message
                }
            } catch (e: Exception) {
                escaneoError = "No se pudo validar el código QR."
            } finally {
                escaneoLoading = false
            }
        }
    }

    fun limpiarResultadoEscaneo() {
        escaneoMensaje = null
        escaneoError = null
        escaneoPedido = null
    }

    fun errorCamara(mensaje: String) {
        escaneoError = mensaje
    }
}
