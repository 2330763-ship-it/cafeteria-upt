package comedorapp.ui.carrito

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import comedorapp.models.CartItem
import comedorapp.models.aMoneda
import comedorapp.models.maxTiempo
import comedorapp.ui.ComedorViewModel
import comedorapp.ui.components.EmptyState
import comedorapp.ui.components.TiempoPreparacionBadge

/** Carrito con cantidades editables, subtotales y total. */
@Composable
fun CarritoScreen(
    vm: ComedorViewModel,
    onIrAlMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (vm.carrito.isEmpty()) {
        EmptyState(
            titulo = "Tu carrito está vacío",
            mensaje = "Agrega productos desde el menú para preparar tu pedido.",
            modifier = modifier.fillMaxSize(),
            icon = Icons.Filled.ShoppingCart,
            accion = {
                Button(onClick = onIrAlMenu) { Text("Ver el menú") }
            },
        )
        return
    }

    Column(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            vm.carritoError?.let { mensaje ->
                item(key = "error-carrito") {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(mensaje, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            TextButton(onClick = { vm.limpiarErrorCarrito() }) { Text("OK") }
                        }
                    }
                }
            }

            items(vm.carrito, key = { it.clave }) { item ->
                CartItemCard(
                    item = item,
                    onMenos = {
                        if (item.esPromocion) vm.cambiarCantidadPromocion(item.promocion!!.id, -1)
                        else vm.cambiarCantidad(item.producto!!.id, -1)
                    },
                    onMas = {
                        if (item.esPromocion) vm.cambiarCantidadPromocion(item.promocion!!.id, +1)
                        else vm.cambiarCantidad(item.producto!!.id, +1)
                    },
                    onQuitar = {
                        if (item.esPromocion) vm.quitarPromocionDelCarrito(item.promocion!!.id)
                        else vm.quitarDelCarrito(item.producto!!.id)
                    },
                )
            }
        }

        Surface(tonalElevation = 3.dp) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (vm.carritoCantidadTotal == 1) "1 artículo" else "${vm.carritoCantidadTotal} artículos",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = vm.carritoTotal.aMoneda(),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
                val tiempoMax = vm.carrito.mapNotNull { it.tiempoPreparacion }.maxTiempo()
                if (tiempoMax != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Tiempo estimado de preparación:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TiempoPreparacionBadge(tiempo = tiempoMax, compacto = true)
                    }
                }
                HorizontalDivider()
                Button(
                    onClick = { vm.crearPedido() },
                    enabled = !vm.creandoPedido,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Text(if (vm.creandoPedido) "Enviando pedido…" else "Realizar pedido")
                }
                Text(
                    text = "El pago es en efectivo al recoger tu pedido.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CartItemCard(
    item: CartItem,
    onMenos: () -> Unit,
    onMas: () -> Unit,
    onQuitar: () -> Unit,
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.nombre,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (item.esPromocion) {
                        Text(
                            text = "Combo: " + item.promocion!!.componentes.joinToString(", ") {
                                "${it.nombreProducto} x${it.cantidad}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = if (item.esPromocion) {
                            "Combo a ${item.precioUnitario.aMoneda()} c/u"
                        } else {
                            "${item.precioUnitario.aMoneda()} c/u"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onQuitar) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "Quitar ${item.nombre}",
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(onClick = onMenos) {
                    Icon(Icons.Filled.Remove, contentDescription = "Menos")
                }
                Text(
                    text = item.cantidad.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.width(44.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                FilledTonalIconButton(onClick = onMas) {
                    Icon(Icons.Filled.Add, contentDescription = "Más")
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = item.subtotal.aMoneda(),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
