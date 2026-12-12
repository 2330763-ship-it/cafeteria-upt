package comedorapp.platform

/**
 * Almacenamiento temporal del token JWT.
 *
 * Nota de arquitectura: en la Fase 3 se usa una solución simple (SharedPreferences en
 * Android y memoria en Desktop). En la Fase 4 se reemplazará por DataStore cifrado.
 */
interface TokenStore {
    fun getToken(): String?
    fun saveToken(token: String)
    fun clear()
}

/** Crea el almacenamiento de token de la plataforma actual. */
expect fun createTokenStore(): TokenStore
