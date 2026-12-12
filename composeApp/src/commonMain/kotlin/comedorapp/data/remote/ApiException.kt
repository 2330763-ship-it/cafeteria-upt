package comedorapp.data.remote

/**
 * Error de la API con un mensaje ya listo para mostrarse al usuario.
 *
 * [status] = 0 indica un error de red (no se pudo contactar al servidor).
 */
class ApiException(
    val status: Int,
    val codigo: String? = null,
    override val message: String,
) : Exception(message) {
    val esErrorDeRed: Boolean get() = status == 0
    val esSesionExpirada: Boolean get() = status == 401
}
