package comedorapp.sensors

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.gms.tasks.Task
import comedorapp.platform.AndroidContextHolder
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** Implementación Android de [LocationProvider] con FusedLocationProviderClient. */
object AndroidLocationProvider : LocationProvider {

    override val soportado: Boolean = true

    private fun context(): Context = AndroidContextHolder.applicationContext

    override fun permisoConcedido(): Boolean {
        val context = context()
        val fina = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val gruesa = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        return fina || gruesa
    }

    override fun ubicacionHabilitada(): Boolean {
        val manager = context().getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return runCatching {
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }.getOrDefault(false)
    }

    override fun solicitarPermiso(onResult: (Boolean) -> Unit) {
        if (permisoConcedido()) {
            onResult(true)
            return
        }
        LocationPermissionCoordinator.solicitar(onResult)
    }

    override fun abrirAjustes() {
        val context = context()
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    override fun abrirAjustesUbicacion() {
        val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context().startActivity(intent) }
    }

    @SuppressLint("MissingPermission")
    override suspend fun obtenerUbicacionActual(): UbicacionResultado {
        if (!permisoConcedido()) {
            return UbicacionResultado.Error("Necesitas permitir la ubicación para marcar que ya llegaste.")
        }
        if (!ubicacionHabilitada()) {
            return UbicacionResultado.Error("La ubicación del dispositivo está desactivada. Actívala e inténtalo de nuevo.")
        }
        return try {
            val client = LocationServices.getFusedLocationProviderClient(context())
            val cancelacion = CancellationTokenSource()
            val ubicacion = client
                .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cancelacion.token)
                .awaitLocation()
            if (ubicacion == null) {
                UbicacionResultado.Error("No se pudo obtener tu ubicación. Inténtalo de nuevo.")
            } else {
                UbicacionResultado.Ok(Ubicacion(ubicacion.latitude, ubicacion.longitude))
            }
        } catch (e: Exception) {
            UbicacionResultado.Error(
                "No se pudo obtener tu ubicación: ${e.message ?: "error desconocido"}.",
            )
        }
    }
}

actual fun createLocationProvider(): LocationProvider = AndroidLocationProvider

private suspend fun Task<Location?>.awaitLocation(): Location? =
    suspendCancellableCoroutine { continuation ->
        addOnSuccessListener { location -> continuation.resume(location) }
        addOnFailureListener { continuation.resume(null) }
    }
