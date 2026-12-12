package comedorapp.platform

import android.content.Context

/**
 * Guarda una referencia al Context de la aplicación para poder crear
 * dependencias de plataforma (SharedPreferences) desde el código común.
 *
 * Se inicializa en [mx.edu.upt.comedorapp.ComedorApplication].
 */
object AndroidContextHolder {
    lateinit var applicationContext: Context
        private set

    fun init(context: Context) {
        applicationContext = context.applicationContext
    }
}

private const val PREFS_NAME = "comedorapp_prefs"
private const val TOKEN_KEY = "jwt_token"

private class AndroidTokenStore(context: Context) : TokenStore {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun getToken(): String? = prefs.getString(TOKEN_KEY, null)

    override fun saveToken(token: String) {
        prefs.edit().putString(TOKEN_KEY, token).apply()
    }

    override fun clear() {
        prefs.edit().remove(TOKEN_KEY).apply()
    }
}

actual fun createTokenStore(): TokenStore =
    AndroidTokenStore(AndroidContextHolder.applicationContext)
