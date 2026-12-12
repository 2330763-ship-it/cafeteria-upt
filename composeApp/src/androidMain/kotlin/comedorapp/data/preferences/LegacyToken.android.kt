package comedorapp.data.preferences

import android.content.Context
import comedorapp.platform.AndroidContextHolder

private const val PREFS_NAME = "comedorapp_prefs"
private const val TOKEN_KEY = "jwt_token"

actual fun readLegacyToken(): String? {
    val prefs = AndroidContextHolder.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    return prefs.getString(TOKEN_KEY, null)
}

actual fun clearLegacyToken() {
    val prefs = AndroidContextHolder.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    prefs.edit().remove(TOKEN_KEY).apply()
}
