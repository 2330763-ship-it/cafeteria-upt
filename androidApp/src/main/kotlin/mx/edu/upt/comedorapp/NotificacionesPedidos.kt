package mx.edu.upt.comedorapp

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** Canal y construcción de notificaciones de pedidos. */
object NotificacionesPedidos {

    const val CANAL_PEDIDOS = "Pedidos"

    fun crearCanal(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val canal = NotificationChannel(
            CANAL_PEDIDOS,
            "Pedidos",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Cambios de estado, pedido listo y recordatorios de recogida."
            enableVibration(true)
        }
        context.getSystemService(NotificationManager::class.java)
            ?.createNotificationChannel(canal)
    }

    fun mostrar(context: Context, titulo: String, cuerpo: String, pedidoId: Int?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            pedidoId?.let { putExtra(MainActivity.EXTRA_PEDIDO_ID, it) }
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            pedidoId ?: 0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notificacion = NotificationCompat.Builder(context, CANAL_PEDIDOS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(titulo)
            .setContentText(cuerpo)
            .setStyle(NotificationCompat.BigTextStyle().bigText(cuerpo))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setColor(ContextCompat.getColor(context, R.color.ic_launcher_background))
            .build()

        runCatching {
            NotificationManagerCompat.from(context)
                .notify(pedidoId ?: System.currentTimeMillis().toInt(), notificacion)
        }
    }
}
