package comedorapp.data.remote

import comedorapp.platform.TokenStore
import comedorapp.shared.ApiError
import comedorapp.shared.AuthResponse
import comedorapp.shared.CambiarEstadoRequest
import comedorapp.shared.CategoriaDto
import comedorapp.shared.ChatAsistenteRequest
import comedorapp.shared.ChatAsistenteResponse
import comedorapp.shared.ChatAsistenteTurno
import comedorapp.shared.ConfigCafeteriaDto
import comedorapp.shared.CrearMensajeRequest
import comedorapp.shared.CrearPedidoRequest
import comedorapp.shared.CrearResenaRequest
import comedorapp.shared.EstadoPedido
import comedorapp.shared.LlegadaRequest
import comedorapp.shared.LoginRequest
import comedorapp.shared.MensajePedidoDto
import comedorapp.shared.MensajeResponse
import comedorapp.shared.PedidoDto
import comedorapp.shared.ProductoDto
import comedorapp.shared.PromocionDto
import comedorapp.shared.RegistrarDispositivoRequest
import comedorapp.shared.RegistroRequest
import comedorapp.shared.ResenasProductoDto
import comedorapp.shared.UsuarioDto
import comedorapp.shared.ValidarQrRequest
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException

/**
 * Cliente de la API REST de ComedorApp.
 *
 * Usa los DTOs del módulo `shared` y agrega el token JWT a las peticiones protegidas.
 * Traduce los códigos HTTP a mensajes claros en español.
 */
class ApiService(
    baseUrl: String,
    private val tokenStore: TokenStore,
    private val client: HttpClient,
) {
    private val baseUrl = baseUrl.trimEnd('/')

    private fun url(path: String) = "$baseUrl$path"

    // ===================== AUTH =====================

    suspend fun login(req: LoginRequest): AuthResponse = execute(auth = false) {
        client.post(url("/auth/login")) { setBody(req) }
    }

    suspend fun registro(req: RegistroRequest): AuthResponse = execute(auth = false) {
        client.post(url("/auth/registro")) { setBody(req) }
    }

    suspend fun me(): UsuarioDto = execute(auth = true) {
        client.get(url("/me")) { aplicarAuth(true) }
    }

    // ===================== MENÚ =====================

    suspend fun categorias(): List<CategoriaDto> = execute(auth = false) {
        client.get(url("/categorias"))
    }

    suspend fun productos(categoriaId: Int?): List<ProductoDto> = execute(auth = false) {
        client.get(url("/productos")) {
            categoriaId?.let { parameter("categoria", it) }
        }
    }

    suspend fun promociones(): List<PromocionDto> = execute(auth = false) {
        client.get(url("/promociones"))
    }

    // ===================== RESEÑAS =====================

    suspend fun resenasProducto(productoId: Int): ResenasProductoDto = execute(auth = true) {
        client.get(url("/productos/$productoId/resenas")) { aplicarAuth(true) }
    }

    suspend fun crearResena(productoId: Int, req: CrearResenaRequest): ResenasProductoDto = execute(auth = true) {
        client.post(url("/productos/$productoId/resenas")) {
            aplicarAuth(true)
            setBody(req)
        }
    }

    // ===================== ASISTENTE =====================

    suspend fun asistenteChat(req: ChatAsistenteRequest): ChatAsistenteResponse = execute(auth = true) {
        client.post(url("/asistente/chat")) {
            aplicarAuth(true)
            setBody(req)
        }
    }

    // ===================== PEDIDOS =====================

    suspend fun crearPedido(req: CrearPedidoRequest): PedidoDto = execute(auth = true) {
        client.post(url("/pedidos")) {
            aplicarAuth(true)
            setBody(req)
        }
    }

    suspend fun pedidos(): List<PedidoDto> = execute(auth = true) {
        client.get(url("/pedidos")) { aplicarAuth(true) }
    }

    suspend fun confirmarPedido(id: Int): PedidoDto = execute(auth = true) {
        client.post(url("/pedidos/$id/confirmar")) { aplicarAuth(true) }
    }

    suspend fun cancelarPedido(id: Int): PedidoDto = execute(auth = true) {
        client.post(url("/pedidos/$id/cancelar")) { aplicarAuth(true) }
    }

    /** Consulta un pedido puntual (se usa al abrir una notificación push del empleado). */
    suspend fun pedido(id: Int): PedidoDto = execute(auth = true) {
        client.get(url("/pedidos/$id")) { aplicarAuth(true) }
    }

    /** Cuerpo con las coordenadas GPS validadas por el servidor al marcar "Ya llegué". */
    suspend fun marcarLlegue(id: Int, req: LlegadaRequest): PedidoDto = execute(auth = true) {
        client.post(url("/pedidos/$id/llegue")) {
            aplicarAuth(true)
            setBody(req)
        }
    }

    // ===================== CHAT DEL PEDIDO =====================

    /** Mensajes del pedido. Con [desde] solo devuelve los posteriores a ese id. */
    suspend fun mensajesPedido(pedidoId: Int, desde: Int? = null): List<MensajePedidoDto> = execute(auth = true) {
        client.get(url("/pedidos/$pedidoId/mensajes")) {
            aplicarAuth(true)
            desde?.let { parameter("desde", it) }
        }
    }

    suspend fun enviarMensajePedido(pedidoId: Int, texto: String): MensajePedidoDto = execute(auth = true) {
        client.post(url("/pedidos/$pedidoId/mensajes")) {
            aplicarAuth(true)
            setBody(CrearMensajeRequest(texto))
        }
    }

    // ===================== EMPLEADO =====================

    suspend fun pedidosEmpleado(estado: EstadoPedido?): List<PedidoDto> = execute(auth = true) {
        client.get(url("/empleado/pedidos")) {
            aplicarAuth(true)
            estado?.let { parameter("estado", it.name) }
        }
    }

    suspend fun cambiarEstadoEmpleado(id: Int, estado: EstadoPedido): PedidoDto = execute(auth = true) {
        client.patch(url("/empleado/pedidos/$id/estado")) {
            aplicarAuth(true)
            setBody(CambiarEstadoRequest(estado))
        }
    }

    suspend fun validarQr(codigoQr: String): PedidoDto = execute(auth = true) {
        client.post(url("/empleado/pedidos/validar-qr")) {
            aplicarAuth(true)
            setBody(ValidarQrRequest(codigoQr))
        }
    }

    // ===================== CONFIGURACIÓN =====================

    /** Ubicación pública de la cafetería para calcular la distancia aproximada. */
    suspend fun configCafeteria(): ConfigCafeteriaDto = execute(auth = false) {
        client.get(url("/config/cafeteria"))
    }

    // ===================== DISPOSITIVOS / PUSH =====================

    suspend fun registrarDispositivo(tokenFcm: String): MensajeResponse = execute(auth = true) {
        client.post(url("/dispositivos")) {
            aplicarAuth(true)
            setBody(RegistrarDispositivoRequest(tokenFcm = tokenFcm))
        }
    }

    suspend fun eliminarDispositivo(tokenFcm: String): MensajeResponse = execute(auth = true) {
        client.delete(url("/dispositivos")) {
            aplicarAuth(true)
            parameter("token", tokenFcm)
        }
    }

    suspend fun enviarNotificacionPrueba(): MensajeResponse = execute(auth = true) {
        client.post(url("/dispositivos/prueba")) { aplicarAuth(true) }
    }

    // ===================== INTERNO =====================

    private fun HttpRequestBuilder.aplicarAuth(auth: Boolean) {
        if (auth) {
            tokenStore.getToken()?.let { header(HttpHeaders.Authorization, "Bearer $it") }
        }
    }

    private suspend inline fun <reified T> execute(
        auth: Boolean,
        crossinline block: suspend () -> HttpResponse,
    ): T {
        val response = try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpRequestTimeoutException) {
            throw ApiException(
                status = 0,
                codigo = "NETWORK",
                message = "El servidor está tardando en responder.\nRevisa tu conexión e inténtalo de nuevo en un momento.",
            )
        } catch (e: Throwable) {
            throw ApiException(
                status = 0,
                codigo = "NETWORK",
                message = "No se pudo conectar con el servidor.\nRevisa tu conexión e inténtalo de nuevo.",
            )
        }
        return decode(response, auth)
    }

    private suspend inline fun <reified T> decode(response: HttpResponse, auth: Boolean): T {
        if (response.status.isSuccess()) {
            return try {
                response.body<T>()
            } catch (e: Exception) {
                throw ApiException(
                    status = response.status.value,
                    codigo = "PARSE",
                    message = "El servidor devolvió una respuesta inesperada.",
                )
            }
        }

        val apiError: ApiError? = try {
            response.body<ApiError>()
        } catch (e: Exception) {
            null
        }

        if (auth && response.status == HttpStatusCode.Unauthorized) {
            tokenStore.clear()
        }

        throw ApiException(
            status = response.status.value,
            codigo = apiError?.codigo,
            message = mensajeError(response.status, apiError?.error, auth),
        )
    }

    private fun mensajeError(status: HttpStatusCode, mensajeServidor: String?, auth: Boolean): String {
        if (!mensajeServidor.isNullOrBlank()) return mensajeServidor
        return when (status) {
            HttpStatusCode.Unauthorized ->
                if (auth) "Tu sesión expiró. Vuelve a iniciar sesión."
                else "Correo o contraseña incorrectos."

            HttpStatusCode.Forbidden -> "No tienes permisos para realizar esta acción."
            HttpStatusCode.NotFound -> "No se encontró el recurso solicitado."
            HttpStatusCode.Conflict -> "La acción no se pudo completar por un conflicto de estado."
            HttpStatusCode.BadRequest -> "Datos inválidos. Revisa la información e inténtalo de nuevo."
            else ->
                if (status.value >= 500) "El servidor tuvo un problema. Inténtalo más tarde."
                else "Ocurrió un error inesperado (${status.value})."
        }
    }
}
