package comedorapp.ui.empleado

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import comedorapp.platform.PlatformBackHandler
import comedorapp.push.PushRouter
import comedorapp.models.UiState
import comedorapp.ui.ComedorViewModel
import comedorapp.ui.chat.ChatPedidoScreen
import comedorapp.ui.cuenta.CuentaScreen

private enum class EmpleadoTab(
    val titulo: String,
    val etiqueta: String,
    val icono: ImageVector,
) {
    PEDIDOS("Pedidos", "Pedidos", Icons.AutoMirrored.Filled.ReceiptLong),
    ESCANER("Escáner QR", "Escáner", Icons.Filled.QrCodeScanner),
    CUENTA("Mi cuenta", "Cuenta", Icons.Filled.Person),
}

/** Contenedor del modo empleado: pedidos, escáner QR y cuenta. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmpleadoMainScreen(vm: ComedorViewModel) {
    var tab by remember { mutableStateOf(EmpleadoTab.PEDIDOS) }

    // Al tocar una notificación push, abrimos el pedido correspondiente.
    val pedidoDesdePush by PushRouter.pedidoId.collectAsState()
    LaunchedEffect(pedidoDesdePush) {
        if (pedidoDesdePush != null) {
            tab = EmpleadoTab.PEDIDOS
            vm.abrirPedidoEmpleado(pedidoDesdePush!!)
            PushRouter.consumir()
        }
    }

    // Polling razonable mientras la pestaña de pedidos está visible.
    DisposableEffect(tab) {
        if (tab == EmpleadoTab.PEDIDOS) {
            vm.iniciarPollingEmpleado()
        }
        onDispose {
            if (tab == EmpleadoTab.PEDIDOS) vm.detenerPollingEmpleado()
        }
    }

    if (vm.chatPedido != null) {
        ChatPedidoScreen(vm = vm, onBack = { vm.cerrarChat() })
        return
    }

    val detalle = vm.empleadoDetalle
    if (detalle != null) {
        EmpleadoPedidoDetalleScreen(
            pedido = detalle,
            vm = vm,
            onBack = { vm.seleccionarPedidoEmpleado(null) },
        )
        return
    }

    PlatformBackHandler(enabled = tab != EmpleadoTab.PEDIDOS) {
        tab = EmpleadoTab.PEDIDOS
    }

    val mensajesNoLeidos = (vm.empleadoPedidos as? UiState.Success)
        ?.data
        ?.sumOf { it.mensajesNoLeidos }
        ?: 0

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tab.titulo) },
                actions = {
                    if (tab == EmpleadoTab.PEDIDOS) {
                        IconButton(onClick = { vm.cargarPedidosEmpleado() }) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Actualizar")
                        }
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                EmpleadoTab.entries.forEach { destino ->
                    NavigationBarItem(
                        selected = tab == destino,
                        onClick = { tab = destino },
                        icon = {
                            if (destino == EmpleadoTab.PEDIDOS && mensajesNoLeidos > 0) {
                                BadgedBox(
                                    badge = { Badge { Text(mensajesNoLeidos.toString()) } },
                                ) {
                                    Icon(destino.icono, contentDescription = destino.etiqueta)
                                }
                            } else {
                                Icon(destino.icono, contentDescription = destino.etiqueta)
                            }
                        },
                        label = { Text(destino.etiqueta) },
                    )
                }
            }
        },
    ) { padding ->
        Surface(
            modifier = Modifier.fillMaxSize().padding(padding),
            color = MaterialTheme.colorScheme.background,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                when (tab) {
                    EmpleadoTab.PEDIDOS -> EmpleadoPedidosScreen(
                        vm = vm,
                        onPedidoClick = { vm.seleccionarPedidoEmpleado(it) },
                    )

                    EmpleadoTab.ESCANER -> EscannerQrScreen(vm = vm)

                    EmpleadoTab.CUENTA -> CuentaScreen(vm = vm)
                }
            }
        }
    }
}
