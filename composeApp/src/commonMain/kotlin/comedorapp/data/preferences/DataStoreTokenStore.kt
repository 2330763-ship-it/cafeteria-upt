package comedorapp.data.preferences

import comedorapp.platform.TokenStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class DataStoreTokenStore(
    private val prefs: UserPreferences,
) : TokenStore {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var cached: String? = runBlocking(Dispatchers.IO) {
        val existing = prefs.getToken()
        if (existing != null) {
            existing
        } else {
            val legacy = readLegacyToken()
            if (!legacy.isNullOrBlank()) {
                prefs.saveToken(legacy)
                clearLegacyToken()
                legacy
            } else {
                null
            }
        }
    }

    override fun getToken(): String? = cached

    override fun saveToken(token: String) {
        cached = token
        scope.launch {
            prefs.saveToken(token)
            clearLegacyToken()
        }
    }

    override fun clear() {
        cached = null
        scope.launch { prefs.clearSession() }
    }
}
