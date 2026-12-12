package comedorapp.platform

/** Almacenamiento en memoria solo para la app de escritorio (pruebas rápidas). */
private class InMemoryTokenStore : TokenStore {
    private var token: String? = null

    override fun getToken(): String? = token

    override fun saveToken(token: String) {
        this.token = token
    }

    override fun clear() {
        token = null
    }
}

actual fun createTokenStore(): TokenStore = InMemoryTokenStore()
