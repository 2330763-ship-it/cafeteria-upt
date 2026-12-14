package comedorapp.platform

/**
 * Almacenamiento del token JWT.
 *
 * La implementación usa DataStore con cifrado en Android vía Android Keystore.
 */
interface TokenStore {
    fun getToken(): String?
    fun saveToken(token: String)
    fun clear()
}

/** Crea el almacenamiento de token de la plataforma actual. */
expect fun createTokenStore(): TokenStore
