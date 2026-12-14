package comedorapp.data.repository

import comedorapp.data.local.dao.PedidoDao
import comedorapp.data.local.dao.ProductoDao
import comedorapp.data.local.dao.UsuarioDao
import comedorapp.data.local.toComponenteEntities
import comedorapp.data.local.toDto
import comedorapp.data.local.toEntity
import comedorapp.data.local.toItemEntities
import comedorapp.data.local.toPromocionComponenteEntities
import comedorapp.data.local.toPromocionEntities
import comedorapp.data.preferences.UserPreferences
import comedorapp.data.remote.ApiException
import comedorapp.data.remote.ApiService
import comedorapp.platform.TokenStore
import comedorapp.shared.AuthResponse
import comedorapp.shared.ChatAsistenteRequest
import comedorapp.shared.ChatAsistenteResponse
import comedorapp.shared.ChatAsistenteTurno
import comedorapp.shared.ConfigCafeteriaDto
import comedorapp.shared.CrearPedidoRequest
import comedorapp.shared.CrearResenaRequest
import comedorapp.shared.EstadoPedido
import comedorapp.shared.LlegadaRequest
import comedorapp.shared.LoginRequest
import comedorapp.shared.MensajePedidoDto
import comedorapp.shared.PedidoDto
import comedorapp.shared.PedidoItemRequest
import comedorapp.shared.PedidoProductoDto
import comedorapp.shared.PedidoPromocionDto
import comedorapp.shared.PedidoPromocionRequest
import comedorapp.shared.RegistroRequest
import comedorapp.shared.ResenasProductoDto
import comedorapp.shared.TiempoPreparacion
import comedorapp.shared.UsuarioDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

sealed class SyncResult {
    data object Ok : SyncResult()
    data class SinConexion(val mensaje: String = "Sin conexión. Mostrando datos guardados.") : SyncResult()
    data class Error(val mensaje: String) : SyncResult()
}

/**
 * Repositorio offline-first.
 *
 * La UI observa siempre Room (Flow). Los refrescos van a la API y actualizan Room.
 * Las operaciones de escritura requieren conexión.
 */
class ComedorRepository(
    private val api: ApiService,
    private val tokenStore: TokenStore,
    private val usuarioDao: UsuarioDao,
    private val productoDao: ProductoDao,
    private val pedidoDao: PedidoDao,
    private val prefs: UserPreferences,
) {
    fun tokenActual(): String? = tokenStore.getToken()

    fun observarUsuario(): Flow<UsuarioDto?> = usuarioDao.observarUsuario().map { it?.toDto() }

    fun observarCategorias() = productoDao.observarCategorias().map { list -> list.map { it.toDto() } }

    fun observarProductos(categoriaId: Int?) =
        if (categoriaId == null) productoDao.observarProductos().map { list -> list.map { it.toDto() } }
        else productoDao.observarProductosPorCategoria(categoriaId).map { list -> list.map { it.toDto() } }

    fun observarPromociones() =
        combine(productoDao.observarPromociones(), productoDao.observarComponentesPromociones()) { promos, componentes ->
            val porPromo = componentes.groupBy { it.promocionId }
            promos.map { it.toDto(porPromo[it.id].orEmpty()) }
        }

    // ===================== RESEÑAS (requieren conexión) =====================

    suspend fun resenasProducto(productoId: Int): ResenasProductoDto = api.resenasProducto(productoId)

    suspend fun crearResena(productoId: Int, calificacion: Int, comentario: String): ResenasProductoDto =
        api.crearResena(productoId, CrearResenaRequest(calificacion, comentario))

    // ===================== ASISTENTE =====================

    suspend fun asistenteChat(mensaje: String, historial: List<ChatAsistenteTurno>): ChatAsistenteResponse =
        api.asistenteChat(ChatAsistenteRequest(mensaje = mensaje, historial = historial))

    fun observarPedidos(): Flow<List<PedidoDto>> =
        combine(
            pedidoDao.observarPedidos(),
            pedidoDao.observarTodosLosItems(),
            pedidoDao.observarTodasLasPromociones(),
            pedidoDao.observarTodosLosComponentesPromociones(),
        ) { pedidos, items, promos, componentes ->
            val itemsPorPedido = items.groupBy { it.pedidoId }
            val promosPorPedido = promos.groupBy { it.pedidoId }
            val componentesPorClave = componentes.groupBy { it.pedidoId to it.promocionId }
            pedidos.map { pedido ->
                val promocionesDto = promosPorPedido[pedido.id].orEmpty().map { promo ->
                    PedidoPromocionDto(
                        promocionId = promo.promocionId,
                        nombrePromocion = promo.nombrePromocion,
                        cantidad = promo.cantidad,
                        precioUnitario = promo.precioUnitario,
                        componentes = componentesPorClave[pedido.id to promo.promocionId].orEmpty().map { comp ->
                            PedidoProductoDto(
                                productoId = comp.productoId,
                                nombreProducto = comp.nombreProducto,
                                cantidad = comp.cantidad,
                                precioUnitario = comp.precioUnitario,
                                tiempoPreparacion = runCatching {
                                    TiempoPreparacion.valueOf(comp.tiempoPreparacion)
                                }.getOrDefault(TiempoPreparacion.INMEDIATO),
                            )
                        },
                    )
                }
                pedido.toDto(itemsPorPedido[pedido.id].orEmpty(), promocionesDto)
            }
        }

    suspend fun refrescarUsuario(): SyncResult = try {
        val usuario = api.me()
        usuarioDao.guardar(usuario.toEntity())
        prefs.setUsuarioLogueado(true)
        SyncResult.Ok
    } catch (e: ApiException) {
        if (e.esErrorDeRed) SyncResult.SinConexion() else SyncResult.Error(e.message ?: "Error al actualizar usuario")
    }

    suspend fun refrescarMenu(): SyncResult = try {
        val categorias = api.categorias()
        val productos = api.productos(null)
        val promociones = api.promociones()
        productoDao.limpiarCategorias()
        productoDao.guardarCategorias(categorias.map { it.toEntity() })
        productoDao.limpiarProductos()
        productoDao.guardarProductos(productos.map { it.toEntity() })
        productoDao.limpiarComponentesPromociones()
        productoDao.limpiarPromociones()
        productoDao.guardarPromociones(promociones.map { it.toEntity() })
        productoDao.guardarComponentesPromociones(promociones.flatMap { it.toComponenteEntities() })
        SyncResult.Ok
    } catch (e: ApiException) {
        if (e.esErrorDeRed) SyncResult.SinConexion() else SyncResult.Error(e.message ?: "Error al actualizar menú")
    }

    suspend fun refrescarPedidos(): SyncResult = try {
        val pedidos = api.pedidos()
        val items = pedidos.flatMap { it.toItemEntities() }
        val promos = pedidos.flatMap { it.toPromocionEntities() }
        val componentes = pedidos.flatMap { it.toPromocionComponenteEntities() }
        pedidoDao.reemplazarPedidos(
            pedidos = pedidos.map { it.toEntity() },
            items = items,
            promociones = promos,
            componentesPromociones = componentes,
        )
        SyncResult.Ok
    } catch (e: ApiException) {
        if (e.esErrorDeRed) SyncResult.SinConexion() else SyncResult.Error(e.message ?: "Error al actualizar pedidos")
    }

    // ===================== AUTH =====================

    suspend fun login(correo: String, password: String): AuthResponse {
        val respuesta = api.login(LoginRequest(correo, password))
        tokenStore.saveToken(respuesta.token)
        usuarioDao.limpiar()
        usuarioDao.guardar(respuesta.usuario.toEntity())
        prefs.setUsuarioLogueado(true)
        return respuesta
    }

    suspend fun registro(nombre: String, correo: String, password: String): AuthResponse {
        val respuesta = api.registro(RegistroRequest(nombre, correo, password))
        tokenStore.saveToken(respuesta.token)
        usuarioDao.limpiar()
        usuarioDao.guardar(respuesta.usuario.toEntity())
        prefs.setUsuarioLogueado(true)
        return respuesta
    }

    suspend fun cerrarSesion(tokenFcm: String? = null) {
        // Desregistrar el dispositivo antes de borrar el JWT (el endpoint requiere auth).
        // Si no hay red o el servidor falla, el cierre de sesión local continúa.
        if (!tokenFcm.isNullOrBlank()) {
            runCatching { api.eliminarDispositivo(tokenFcm) }
        }
        tokenStore.clear()
        usuarioDao.limpiar()
        pedidoDao.limpiarPedidos()
        pedidoDao.limpiarItems()
        pedidoDao.limpiarPromocionesPedido()
        pedidoDao.limpiarComponentesPromocionesPedido()
        prefs.clearSession()
    }

    // ===================== ESCRITURAS (requieren conexión) =====================

    suspend fun crearPedido(
        items: List<PedidoItemRequest>,
        horaRecogida: String? = null,
        promociones: List<PedidoPromocionRequest> = emptyList(),
    ): PedidoDto {
        val pedido = api.crearPedido(
            CrearPedidoRequest(items = items, horaRecogida = horaRecogida, promociones = promociones),
        )
        // refrescar para mantener Room consistente
        refrescarPedidos()
        return pedido
    }

    suspend fun confirmarPedido(id: Int): PedidoDto {
        val pedido = api.confirmarPedido(id)
        refrescarPedidos()
        return pedido
    }

    suspend fun cancelarPedido(id: Int): PedidoDto {
        val pedido = api.cancelarPedido(id)
        refrescarPedidos()
        return pedido
    }

    /** Llegada del estudiante: el servidor valida dueño, estado y radio GPS. */
    suspend fun marcarLlegue(id: Int, latitud: Double, longitud: Double): PedidoDto {
        val pedido = api.marcarLlegue(id, LlegadaRequest(latitud = latitud, longitud = longitud))
        refrescarPedidos()
        return pedido
    }

    suspend fun obtenerPedido(id: Int): PedidoDto = api.pedido(id)

    // ===================== CHAT DEL PEDIDO (requiere conexión) =====================

    suspend fun mensajesPedido(pedidoId: Int, desde: Int? = null): List<MensajePedidoDto> =
        api.mensajesPedido(pedidoId, desde)

    suspend fun enviarMensajePedido(pedidoId: Int, texto: String): MensajePedidoDto =
        api.enviarMensajePedido(pedidoId, texto)

    suspend fun configCafeteria(): ConfigCafeteriaDto = api.configCafeteria()

    // ===================== EMPLEADO =====================

    suspend fun pedidosEmpleado(estado: EstadoPedido?): List<PedidoDto> = api.pedidosEmpleado(estado)

    suspend fun cambiarEstadoEmpleado(id: Int, estado: EstadoPedido): PedidoDto =
        api.cambiarEstadoEmpleado(id, estado)

    suspend fun validarQr(codigoQr: String): PedidoDto = api.validarQr(codigoQr)

    // ===================== DISPOSITIVOS / PUSH =====================

    suspend fun registrarDispositivo(tokenFcm: String) {
        api.registrarDispositivo(tokenFcm)
    }

    suspend fun eliminarDispositivo(tokenFcm: String) {
        api.eliminarDispositivo(tokenFcm)
    }

    suspend fun enviarNotificacionPrueba(): String = api.enviarNotificacionPrueba().mensaje
}
