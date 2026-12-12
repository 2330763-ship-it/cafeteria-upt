package comedorapp.data.repository

import comedorapp.data.remote.ApiService
import comedorapp.platform.TokenStore
import comedorapp.shared.AuthResponse
import comedorapp.shared.CategoriaDto
import comedorapp.shared.CrearPedidoRequest
import comedorapp.shared.LoginRequest
import comedorapp.shared.PedidoDto
import comedorapp.shared.PedidoItemRequest
import comedorapp.shared.ProductoDto
import comedorapp.shared.PromocionDto
import comedorapp.shared.RegistroRequest
import comedorapp.shared.UsuarioDto

/**
 * Punto único de acceso a datos de la app.
 *
 * En la Fase 4 esta clase combinará la red con la base local (Room) y DataStore.
 */
class ComedorRepository(
    private val api: ApiService,
    private val tokenStore: TokenStore,
) {
    fun tokenActual(): String? = tokenStore.getToken()

    fun cerrarSesion() = tokenStore.clear()

    // ===================== AUTH =====================

    suspend fun login(correo: String, password: String): AuthResponse {
        val respuesta = api.login(LoginRequest(correo, password))
        tokenStore.saveToken(respuesta.token)
        return respuesta
    }

    suspend fun registro(nombre: String, correo: String, password: String): AuthResponse {
        val respuesta = api.registro(RegistroRequest(nombre, correo, password))
        tokenStore.saveToken(respuesta.token)
        return respuesta
    }

    suspend fun me(): UsuarioDto = api.me()

    // ===================== MENÚ =====================

    suspend fun categorias(): List<CategoriaDto> = api.categorias()

    suspend fun productos(categoriaId: Int?): List<ProductoDto> = api.productos(categoriaId)

    suspend fun promociones(): List<PromocionDto> = api.promociones()

    // ===================== PEDIDOS =====================

    suspend fun crearPedido(items: List<PedidoItemRequest>, horaRecogida: String? = null): PedidoDto =
        api.crearPedido(CrearPedidoRequest(items = items, horaRecogida = horaRecogida))

    suspend fun pedidos(): List<PedidoDto> = api.pedidos()

    suspend fun confirmarPedido(id: Int): PedidoDto = api.confirmarPedido(id)

    suspend fun cancelarPedido(id: Int): PedidoDto = api.cancelarPedido(id)
}
