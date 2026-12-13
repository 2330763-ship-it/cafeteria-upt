package mx.edu.upt.comedorapp

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.google.firebase.messaging.FirebaseMessaging
import comedorapp.App
import comedorapp.push.AndroidPushManager
import comedorapp.push.PushPermissionCoordinator
import comedorapp.push.PushRouter

class MainActivity : ComponentActivity() {

    private val permisoNotificaciones =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
            PushPermissionCoordinator.notificarResultado(concedido)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        PushPermissionCoordinator.registrarLauncher {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                permisoNotificaciones.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                PushPermissionCoordinator.notificarResultado(true)
            }
        }

        // Recupera/refresca el token FCM. Si google-services.json no está configurado,
        // Firebase lanza una excepción: la app debe seguir funcionando sin push.
        runCatching {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                AndroidPushManager.actualizarTokenDesdeServicio(token)
            }
        }

        manejarIntento(intent)

        enableEdgeToEdge()
        setContent {
            App()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        manejarIntento(intent)
    }

    private fun manejarIntento(intent: Intent?) {
        if (intent == null) return
        // En primer plano usamos un extra Int; si el sistema mostró la notificación
        // en segundo plano, los datos llegan como String.
        val pedidoId = intent.getStringExtra(EXTRA_PEDIDO_ID)?.toIntOrNull()
            ?: intent.getIntExtra(EXTRA_PEDIDO_ID, -1).takeIf { it > 0 }
        if (pedidoId != null && pedidoId > 0) {
            PushRouter.abrirPedido(pedidoId)
        }
    }

    companion object {
        const val EXTRA_PEDIDO_ID = "pedidoId"
    }
}
