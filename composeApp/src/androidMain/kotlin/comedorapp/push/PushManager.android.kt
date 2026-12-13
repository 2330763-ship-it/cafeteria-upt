package comedorapp.push

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.google.firebase.messaging.FirebaseMessaging
import comedorapp.platform.AndroidContextHolder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

private const val PREFS_NAME = "comedorapp_push"
private const val KEY_TOKEN = "fcm_token"
private const val KEY_NOTIFICACIONES = "notificaciones_activas"

/**
 * Implementación Android de [PushManager] basada en Firebase Cloud Messaging.
 *
 * Es un `object` porque el servicio `FirebaseMessagingService` (en el módulo
 * `androidApp`) necesita publicar los tokens renovados sin depender de Koin.
 */
object AndroidPushManager : PushManager {

    private val prefs: android.content.SharedPreferences
        get() = AndroidContextHolder.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _token = MutableStateFlow<String?>(null)
    private var inicializado = false

    override val token: StateFlow<String?> get() {
        inicializar()
        return _token.asStateFlow()
    }

    override val soportado: Boolean = true

    private fun inicializar() {
        if (inicializado) return
        synchronized(this) {
            if (inicializado) return
            _token.value = prefs.getString(KEY_TOKEN, null)
            inicializado = true
        }
    }

    override fun permisoConcedido(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        val context = AndroidContextHolder.applicationContext
        return context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    override fun solicitarPermiso(onResult: (Boolean) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            onResult(true)
            return
        }
        PushPermissionCoordinator.solicitar(onResult)
    }

    override suspend fun obtenerToken(): String? {
        inicializar()
        _token.value?.takeIf { it.isNotBlank() }?.let { return it }

        val token = runCatching { FirebaseMessaging.getInstance().token.await() }.getOrNull()
        if (!token.isNullOrBlank()) {
            guardarToken(token)
        }
        return token?.takeIf { it.isNotBlank() }
    }

    override suspend fun eliminarToken() {
        runCatching { FirebaseMessaging.getInstance().deleteToken().await() }
        guardarToken(null)
    }

    override fun setNotificacionesActivas(activas: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFICACIONES, activas).apply()
    }

    /** Usado por [mx.edu.upt.comedorapp.ComedorFirebaseMessagingService] al renovarse el token. */
    fun actualizarTokenDesdeServicio(token: String) {
        guardarToken(token.takeIf { it.isNotBlank() })
    }

    /** Lectura rápida (SharedPreferences) para el servicio de mensajes. */
    fun notificacionesActivasConfiguradas(): Boolean =
        prefs.getBoolean(KEY_NOTIFICACIONES, true)

    private fun guardarToken(token: String?) {
        inicializar()
        prefs.edit().apply {
            if (token.isNullOrBlank()) remove(KEY_TOKEN) else putString(KEY_TOKEN, token)
        }.apply()
        _token.value = token?.takeIf { it.isNotBlank() }
    }
}

private suspend fun <T> com.google.android.gms.tasks.Task<T>.await(): T =
    suspendCancellableCoroutine { cont ->
        addOnCompleteListener { task ->
            if (task.isSuccessful) {
                cont.resume(task.result)
            } else {
                cont.cancel(task.exception ?: IllegalStateException("Tarea de Firebase falló"))
            }
        }
    }

actual fun createPushManager(): PushManager = AndroidPushManager
