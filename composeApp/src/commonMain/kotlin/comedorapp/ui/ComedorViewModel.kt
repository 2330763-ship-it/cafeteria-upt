package comedorapp.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import comedorapp.data.remote.ApiException
import comedorapp.data.repository.ComedorRepository
import comedorapp.models.CartItem
import comedorapp.models.UiState
import comedorapp.models.esActivo
import comedorapp.shared.CategoriaDto
import comedorapp.shared.PedidoDto
import comedorapp.shared.PedidoItemRequest
import comedorapp.shared.ProductoDto
import comedorapp.shared.PromocionDto
import comedorapp.shared.UsuarioDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

enum class SessionState { Checking, LoggedOut, LoggedIn }

/**
 * Estado observable de la app. Se registra como singleton en Koin para sobrevivir
 * a la navegación entre pantallas (la persistencia definitiva llega en la Fase 4).
 */
class ComedorViewModel(
    private val repository: ComedorRepository,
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

    val carritoTotal: Double get() = carrito.sumOf { it.subtotal }
    val carritoCantidadTotal: Int get() = carrito.sumOf { it.cantidad }

    init {
        scope.launch { bootstrap() }
    }

    // ===================== SESIÓN =====================

    private suspend fun bootstrap() {
        if (repository.tokenActual().isNullOrBlank()) {
            session = SessionState.LoggedOut
            return
        }
        try {
            usuario = repository.me()
            session = SessionState.LoggedIn
            cargarMenuInterno()
            cargarPedidosInterno()
        } catch (e: ApiException) {
            repository.cerrarSesion()
            usuario = null
            authError = if (e.esSesionExpirada) {
                "Tu sesión expiró. Vuelve a iniciar sesión."
            } else {
                e.message
            }
            session = SessionState.LoggedOut
        } catch (e: Exception) {
            usuario = null
            authError = "No se pudo verificar la sesión. Inicia sesión de nuevo."
            session = SessionState.LoggedOut
        }
    }

    fun login(correo: String, password: String) {
        if (authLoading) return
        scope.launch {
            authLoading = true
            authError = null
            try {
                val respuesta = repository.login(correo.trim(), password)
                usuario = respuesta.usuario
                session = SessionState.LoggedIn
                cargarMenuInterno()
                cargarPedidosInterno()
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
                cargarMenuInterno()
                cargarPedidosInterno()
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
        repository.cerrarSesion()
        usuario = null
        authError = null
        carrito.clear()
        carritoError = null
        pedidoError = null
        pedidoRecienCreado = false
        categoriaSeleccionada = null
        categorias = UiState.Loading
        promociones = UiState.Loading
        productos = UiState.Loading
        pedidos = UiState.Loading
        pedidoActual = UiState.Loading
        session = SessionState.LoggedOut
    }

    fun limpiarErrorAuth() {
        authError = null
    }

    // ===================== MENÚ =====================

    fun cargarMenu() {
        scope.launch { cargarMenuInterno() }
    }

    private suspend fun cargarMenuInterno() {
        categorias = UiState.Loading
        promociones = UiState.Loading
        productos = UiState.Loading
        coroutineScope {
            launch { cargarCategorias() }
            launch { cargarPromociones() }
            launch { cargarProductos(categoriaSeleccionada) }
        }
    }

    fun recargarCategorias() = scope.launch { cargarCategorias() }

    fun recargarPromociones() = scope.launch { cargarPromociones() }

    fun recargarProductos() = scope.launch { cargarProductos(categoriaSeleccionada) }

    private suspend fun cargarCategorias() {
        categorias = UiState.Loading
        categorias = try {
            UiState.Success(repository.categorias())
        } catch (e: ApiException) {
            UiState.Failure(e.message)
        }
    }

    private suspend fun cargarPromociones() {
        promociones = UiState.Loading
        promociones = try {
            UiState.Success(repository.promociones())
        } catch (e: ApiException) {
            UiState.Failure(e.message)
        }
    }

    private suspend fun cargarProductos(categoriaId: Int?) {
        productos = UiState.Loading
        productos = try {
            UiState.Success(repository.productos(categoriaId))
        } catch (e: ApiException) {
            UiState.Failure(e.message)
        }
    }

    fun seleccionarCategoria(categoriaId: Int?) {
        categoriaSeleccionada = categoriaId
        scope.launch { cargarProductos(categoriaId) }
    }

    // ===================== PEDIDOS =====================

    fun recargarPedidos() = scope.launch { cargarPedidosInterno() }

    private suspend fun cargarPedidosInterno() {
        pedidos = UiState.Loading
        pedidoActual = UiState.Loading
        try {
            val lista = repository.pedidos()
            pedidos = UiState.Success(lista)
            pedidoActual = UiState.Success(lista.firstOrNull { it.estado.esActivo() })
        } catch (e: ApiException) {
            pedidos = UiState.Failure(e.message)
            pedidoActual = UiState.Failure(e.message)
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
                pedidoActual = UiState.Success(actualizado)
                val lista = (pedidos as? UiState.Success)?.data
                if (lista != null) {
                    pedidos = UiState.Success(lista.map { if (it.id == actualizado.id) actualizado else it })
                }
            } catch (e: ApiException) {
                pedidoError = e.message
            } finally {
                pedidoAccionLoading = false
            }
        }
    }

    fun limpiarErrorPedido() {
        pedidoError = null
    }

    fun consumirPedidoRecienCreado() {
        pedidoRecienCreado = false
    }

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

    fun limpiarErrorCarrito() {
        carritoError = null
    }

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
                cargarPedidosInterno()
            } catch (e: ApiException) {
                carritoError = e.message
            } finally {
                creandoPedido = false
            }
        }
    }
}
