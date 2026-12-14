package comedorapp.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Fastfood
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import comedorapp.platform.PlatformBackHandler
import comedorapp.push.PushRouter
import comedorapp.shared.PedidoDto
import comedorapp.shared.ProductoDto
import comedorapp.models.UiState
import comedorapp.ui.ComedorViewModel
import comedorapp.ui.asistente.AsistenteScreen
import comedorapp.ui.carrito.CarritoScreen
import comedorapp.ui.chat.ChatPedidoScreen
import comedorapp.ui.cuenta.CuentaScreen
import comedorapp.ui.historial.DetallePedidoScreen
import comedorapp.ui.historial.HistorialScreen
import kotlinx.coroutines.launch
import comedorapp.ui.menu.MenuScreen
import comedorapp.ui.pedido.PedidoScreen
import comedorapp.ui.producto.ProductoDetalleScreen

private enum class MainTab(
    val titulo: String,
    val etiqueta: String,
    val icono: ImageVector,
) {
    MENU(titulo = "Menú", etiqueta = "Menú", icono = Icons.Filled.Fastfood),
    CARRITO(titulo = "Tu carrito", etiqueta = "Carrito", icono = Icons.Filled.ShoppingCart),
    PEDIDO(titulo = "Tu pedido", etiqueta = "Pedido", icono = Icons.AutoMirrored.Filled.ReceiptLong),
    HISTORIAL(titulo = "Historial", etiqueta = "Historial", icono = Icons.Filled.History),
    CUENTA(titulo = "Mi cuenta", etiqueta = "Cuenta", icono = Icons.Filled.Person),
}

/**
 * Contenedor principal de la app autenticada: barra superior, navegación inferior
 * y el detalle de producto como pantalla superpuesta.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(vm: ComedorViewModel) {
    var tab by remember { mutableStateOf(MainTab.MENU) }
    var productoDetalle by remember { mutableStateOf<ProductoDto?>(null) }
    var pedidoDetalle by remember { mutableStateOf<PedidoDto?>(null) }
    var avisoSalir by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // Al crear un pedido, saltamos automáticamente a la pestaña de seguimiento.
    LaunchedEffect(vm.pedidoRecienCreado) {
        if (vm.pedidoRecienCreado) {
            tab = MainTab.PEDIDO
            vm.consumirPedidoRecienCreado()
        }
    }

    // Al tocar una notificación push, abrimos el seguimiento del pedido y refrescamos.
    val pedidoDesdePush by PushRouter.pedidoId.collectAsState()
    LaunchedEffect(pedidoDesdePush) {
        if (pedidoDesdePush != null) {
            productoDetalle = null
            pedidoDetalle = null
            tab = MainTab.PEDIDO
            vm.recargarPedidos()
            PushRouter.consumir()
        }
    }

    if (vm.chatPedido != null) {
        ChatPedidoScreen(vm = vm, onBack = { vm.cerrarChat() })
        return
    }

    val detalle = productoDetalle
    if (detalle != null) {
        ProductoDetalleScreen(
            producto = detalle,
            vm = vm,
            onBack = { productoDetalle = null },
        )
        return
    }

    val pedidoSeleccionado = pedidoDetalle
    if (pedidoSeleccionado != null) {
        DetallePedidoScreen(
            pedido = pedidoSeleccionado,
            vm = vm,
            onBack = { pedidoDetalle = null },
            onCalificarProducto = { item ->
                pedidoDetalle = null
                val completo = (vm.productos as? UiState.Success)
                    ?.data
                    ?.firstOrNull { it.id == item.productoId }
                productoDetalle = completo ?: ProductoDto(
                    id = item.productoId,
                    categoriaId = 0,
                    nombre = item.nombreProducto,
                    precio = item.precioUnitario,
                    calificacionPromedio = null,
                    tiempoPreparacion = item.tiempoPreparacion,
                )
            },
        )
        return
    }

    if (vm.asistenteAbierto) {
        AsistenteScreen(vm = vm, onBack = { vm.cerrarAsistente() })
        return
    }

    PlatformBackHandler(enabled = tab != MainTab.MENU || !avisoSalir) {
        if (tab != MainTab.MENU) {
            tab = MainTab.MENU
            avisoSalir = false
        } else {
            avisoSalir = true
            scope.launch {
                snackbarHostState.showSnackbar("Presiona otra vez para salir")
                avisoSalir = false
            }
        }
    }

    val mensajesNoLeidos = (vm.pedidos as? UiState.Success)
        ?.data
        ?.sumOf { it.mensajesNoLeidos }
        ?: 0

    val alRefrescar: (() -> Unit)? = when (tab) {
        MainTab.MENU -> ({ vm.cargarMenu() })
        MainTab.PEDIDO, MainTab.HISTORIAL -> ({ vm.recargarPedidos() })
        MainTab.CARRITO, MainTab.CUENTA -> null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tab.titulo) },
                actions = {
                    if (alRefrescar != null) {
                        IconButton(onClick = alRefrescar) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Actualizar")
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
                MainTab.entries.forEach { destino ->
                    NavigationBarItem(
                        selected = tab == destino,
                        onClick = { tab = destino },
                        icon = {
                            when {
                                destino == MainTab.CARRITO && vm.carritoCantidadTotal > 0 -> {
                                    BadgedBox(
                                        badge = { Badge { Text(vm.carritoCantidadTotal.toString()) } },
                                    ) {
                                        Icon(destino.icono, contentDescription = destino.etiqueta)
                                    }
                                }

                                destino == MainTab.PEDIDO && mensajesNoLeidos > 0 -> {
                                    BadgedBox(
                                        badge = { Badge { Text(mensajesNoLeidos.toString()) } },
                                    ) {
                                        Icon(destino.icono, contentDescription = destino.etiqueta)
                                    }
                                }

                                else -> Icon(destino.icono, contentDescription = destino.etiqueta)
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
                    MainTab.MENU -> MenuScreen(
                        vm = vm,
                        onProductoClick = { productoDetalle = it },
                        onAgregar = { vm.agregarAlCarrito(it) },
                        onAbrirAsistente = { vm.abrirAsistente() },
                    )

                    MainTab.CARRITO -> CarritoScreen(
                        vm = vm,
                        onIrAlMenu = { tab = MainTab.MENU },
                    )

                    MainTab.PEDIDO -> PedidoScreen(
                        vm = vm,
                        onIrAlMenu = { tab = MainTab.MENU },
                    )

                    MainTab.HISTORIAL -> HistorialScreen(
                        vm = vm,
                        onPedidoClick = { pedidoDetalle = it },
                        onCalificarProducto = { item ->
                            val completo = (vm.productos as? UiState.Success)
                                ?.data
                                ?.firstOrNull { it.id == item.productoId }
                            productoDetalle = completo ?: ProductoDto(
                                id = item.productoId,
                                categoriaId = 0,
                                nombre = item.nombreProducto,
                                precio = item.precioUnitario,
                                calificacionPromedio = null,
                                tiempoPreparacion = item.tiempoPreparacion,
                            )
                        },
                    )

                    MainTab.CUENTA -> CuentaScreen(vm = vm)
                }
            }
        }
    }
}
