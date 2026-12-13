package comedorapp

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import comedorapp.ui.ComedorViewModel
import comedorapp.ui.SessionState
import comedorapp.ui.auth.AuthScreen
import comedorapp.ui.empleado.EmpleadoMainScreen
import comedorapp.ui.main.MainScreen
import comedorapp.ui.theme.ComedorTheme
import org.koin.compose.KoinContext
import org.koin.compose.koinInject

/** Punto de entrada común de la app. */
@Composable
fun App() {
    KoinContext {
        ComedorTheme {
            val vm = koinInject<ComedorViewModel>()
            when (vm.session) {
                SessionState.Checking -> SplashScreen()
                SessionState.LoggedOut -> AuthScreen(vm)
                SessionState.LoggedIn -> {
                    // Empleados y estudiantes comparten tema y componentes, pero
                    // cada rol entra a su propio flujo de trabajo.
                    if (vm.esEmpleado) EmpleadoMainScreen(vm) else MainScreen(vm)
                    ExplicacionPermisoNotificaciones(vm)
                    ExplicacionPermisoUbicacion(vm)
                }
            }
        }
    }
}

/** Pantalla breve mientras se valida el token guardado. */
@Composable
private fun SplashScreen() {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Filled.Restaurant,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = "ComedorApp",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(20.dp))
            CircularProgressIndicator()
        }
    }
}

/** Explicación breve antes de solicitar POST_NOTIFICATIONS (Android 13+). */
@Composable
private fun ExplicacionPermisoNotificaciones(vm: ComedorViewModel) {
    if (!vm.explicacionNotificaciones) return
    AlertDialog(
        onDismissRequest = { vm.descartarExplicacionNotificaciones() },
        icon = { Icon(Icons.Filled.NotificationsActive, contentDescription = null) },
        title = { Text("Activa las notificaciones") },
        text = {
            Text(
                "ComedorApp te avisará cuando tu pedido esté listo, cuando falten " +
                    "minutos para recogerlo o si se cancela. Android te pedirá permiso " +
                    "solo una vez.",
            )
        },
        confirmButton = {
            TextButton(onClick = { vm.solicitarPermisoNotificaciones() }) {
                Text("Permitir")
            }
        },
        dismissButton = {
            TextButton(onClick = { vm.descartarExplicacionNotificaciones() }) {
                Text("Ahora no")
            }
        },
    )
}

/**
 * Explicación breve antes de pedir ACCESS_FINE_LOCATION.
 *
 * Solo aparece cuando el estudiante pulsa "Ya llegué": el permiso se pide en
 * contexto, nunca al arrancar la app.
 */
@Composable
private fun ExplicacionPermisoUbicacion(vm: ComedorViewModel) {
    if (!vm.explicacionUbicacion) return
    AlertDialog(
        onDismissRequest = { vm.descartarExplicacionUbicacion() },
        icon = { Icon(Icons.Filled.LocationOn, contentDescription = null) },
        title = { Text("Usa tu ubicación una vez") },
        text = {
            Text(
                "Para confirmar que ya estás en la cafetería leemos tu ubicación " +
                    "solo en el momento en que pulsas \"Ya llegué\". No te rastreamos " +
                    "de forma continua ni guardamos tu recorrido.",
            )
        },
        confirmButton = {
            TextButton(onClick = { vm.solicitarPermisoUbicacion() }) {
                Text("Permitir")
            }
        },
        dismissButton = {
            TextButton(onClick = { vm.descartarExplicacionUbicacion() }) {
                Text("Ahora no")
            }
        },
    )
}
