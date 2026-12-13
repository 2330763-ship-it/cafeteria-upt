package comedorapp.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class UserPreferences(private val dataStore: DataStore<Preferences>) {

    val usuarioLogueado: Flow<Boolean> = dataStore.data.map { it[KEY_USUARIO_LOGUEADO] ?: false }
    val notificacionesActivas: Flow<Boolean> = dataStore.data.map { it[KEY_NOTIFICACIONES] ?: true }
    val ultimaCategoria: Flow<Int?> = dataStore.data.map { it[KEY_ULTIMA_CATEGORIA] }
    val permisoNotificacionesSolicitado: Flow<Boolean> =
        dataStore.data.map { it[KEY_PERMISO_NOTIFICACIONES_SOLICITADO] ?: false }
    val permisoUbicacionSolicitado: Flow<Boolean> =
        dataStore.data.map { it[KEY_PERMISO_UBICACION_SOLICITADO] ?: false }
    val permisoCamaraSolicitado: Flow<Boolean> =
        dataStore.data.map { it[KEY_PERMISO_CAMARA_SOLICITADO] ?: false }
    val token: Flow<String?> = dataStore.data.map { prefs ->
        prefs[KEY_TOKEN]?.let { TokenCipher.decrypt(it) }
    }

    suspend fun getToken(): String? = token.first()

    suspend fun saveToken(token: String) {
        dataStore.edit {
            it[KEY_TOKEN] = TokenCipher.encrypt(token)
            it[KEY_USUARIO_LOGUEADO] = true
        }
    }

    suspend fun clearToken() {
        dataStore.edit {
            it.remove(KEY_TOKEN)
            it[KEY_USUARIO_LOGUEADO] = false
        }
    }

    suspend fun setUsuarioLogueado(value: Boolean) {
        dataStore.edit { it[KEY_USUARIO_LOGUEADO] = value }
    }

    suspend fun setNotificacionesActivas(value: Boolean) {
        dataStore.edit { it[KEY_NOTIFICACIONES] = value }
    }

    suspend fun setPermisoNotificacionesSolicitado(value: Boolean) {
        dataStore.edit { it[KEY_PERMISO_NOTIFICACIONES_SOLICITADO] = value }
    }

    suspend fun setPermisoUbicacionSolicitado(value: Boolean) {
        dataStore.edit { it[KEY_PERMISO_UBICACION_SOLICITADO] = value }
    }

    suspend fun setPermisoCamaraSolicitado(value: Boolean) {
        dataStore.edit { it[KEY_PERMISO_CAMARA_SOLICITADO] = value }
    }

    suspend fun setUltimaCategoria(categoriaId: Int?) {
        dataStore.edit {
            if (categoriaId == null) it.remove(KEY_ULTIMA_CATEGORIA) else it[KEY_ULTIMA_CATEGORIA] = categoriaId
        }
    }

    suspend fun clearSession() {
        dataStore.edit {
            it.remove(KEY_TOKEN)
            it[KEY_USUARIO_LOGUEADO] = false
            it.remove(KEY_ULTIMA_CATEGORIA)
            // notificacionesActivas se conserva como preferencia del dispositivo
        }
    }

    companion object {
        private val KEY_TOKEN = stringPreferencesKey("token")
        private val KEY_USUARIO_LOGUEADO = booleanPreferencesKey("usuario_logueado")
        private val KEY_NOTIFICACIONES = booleanPreferencesKey("notificaciones_activas")
        private val KEY_PERMISO_NOTIFICACIONES_SOLICITADO = booleanPreferencesKey("permiso_notificaciones_solicitado")
        private val KEY_PERMISO_UBICACION_SOLICITADO = booleanPreferencesKey("permiso_ubicacion_solicitado")
        private val KEY_PERMISO_CAMARA_SOLICITADO = booleanPreferencesKey("permiso_camara_solicitado")
        private val KEY_ULTIMA_CATEGORIA = intPreferencesKey("ultima_categoria")
    }
}
