package comedorapp.ui.menu

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Fastfood
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import comedorapp.models.UiState
import comedorapp.models.aMoneda
import comedorapp.models.fechaCorta
import comedorapp.shared.ProductoDto
import comedorapp.shared.PromocionDto
import comedorapp.ui.ComedorViewModel
import comedorapp.ui.components.EmptyState
import comedorapp.ui.components.ErrorState
import comedorapp.ui.components.LoadingState
import comedorapp.ui.components.TiempoPreparacionBadge

/** Pantalla de menú: promociones, chips de categorías y productos. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MenuScreen(
    vm: ComedorViewModel,
    onProductoClick: (ProductoDto) -> Unit,
    onAgregar: (ProductoDto) -> Unit,
    modifier: Modifier = Modifier,
    onAbrirAsistente: () -> Unit = {},
) {
    val categorias = (vm.categorias as? UiState.Success)?.data.orEmpty()
    val iconoPorCategoria = categorias.associate { it.id to iconoParaCategoria(it.nombre) }
    var promoSeleccionada by remember { mutableStateOf<PromocionDto?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        vm.carritoError?.let { mensaje ->
            item(key = "carrito-error") {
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
        vm.syncMensaje?.let { mensaje ->
            item(key = "sync-msg") {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = mensaje,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }

        item(key = "asistente") { AsistenteBanner(onAbrirAsistente) }
        item(key = "promociones") { PromocionesSection(vm, onPromoClick = { promoSeleccionada = it }) }
        item(key = "categorias") { CategoriasSection(vm) }

        item(key = "titulo-productos") {
            Text(
                text = "Productos",
                style = MaterialTheme.typography.titleLarge,
            )
        }

        when (val estado = vm.productos) {
            is UiState.Loading -> item(key = "productos-loading") {
                LoadingState(
                    modifier = Modifier.fillMaxWidth().height(240.dp),
                    mensaje = "Cargando productos...",
                )
            }

            is UiState.Failure -> item(key = "productos-error") {
                ErrorState(
                    mensaje = estado.message,
                    modifier = Modifier.fillMaxWidth().height(260.dp),
                    onReintentar = { vm.recargarProductos() },
                )
            }

            is UiState.Success ->
                if (estado.data.isEmpty()) {
                    item(key = "productos-vacio") {
                        EmptyState(
                            titulo = "Sin productos",
                            mensaje = "No hay productos disponibles en esta categoría.",
                            modifier = Modifier.fillMaxWidth().height(260.dp),
                            icon = Icons.Filled.Fastfood,
                        )
                    }
                } else {
                    items(estado.data, key = { it.id }) { producto ->
                        ProductoCard(
                            producto = producto,
                            icono = iconoPorCategoria[producto.categoriaId] ?: Icons.Filled.Fastfood,
                            onVerDetalle = { onProductoClick(producto) },
                            onAgregar = { onAgregar(producto) },
                        )
                    }
                }
        }
    }

    promoSeleccionada?.let { promo ->
        ModalBottomSheet(onDismissRequest = { promoSeleccionada = null }) {
            PromocionDetalleContenido(
                promo = promo,
                vm = vm,
                onAgregado = { promoSeleccionada = null },
            )
        }
    }
}

@Composable
private fun PromocionDetalleContenido(
    promo: PromocionDto,
    vm: ComedorViewModel,
    onAgregado: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(promo.titulo, style = MaterialTheme.typography.titleLarge)
        if (promo.descripcion.isNotBlank()) {
            Text(
                text = promo.descripcion,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text("Incluye", style = MaterialTheme.typography.titleSmall)
        if (promo.componentes.isEmpty()) {
            Text(
                text = "Esta promoción todavía no tiene productos configurados.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        } else {
            promo.componentes.forEach { componente ->
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${componente.nombreProducto} x${componente.cantidad}",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = (componente.precioUnitario * componente.cantidad).aMoneda(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        HorizontalDivider()
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Precio normal", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(promo.precioNormalTotal.aMoneda(), style = MaterialTheme.typography.bodyMedium)
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Precio del combo", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(
                text = promo.precioCombo.aMoneda(),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
        }
        if (promo.ahorro > 0.0) {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Ahorras ${promo.ahorro.aMoneda()}",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
        promo.vigenteHasta?.let {
            Text(
                text = "Vigente hasta ${it.fechaCorta()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        vm.carritoError?.let { mensaje ->
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = mensaje,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
        Button(
            onClick = {
                if (vm.agregarPromocionAlCarrito(promo)) onAgregado()
            },
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            Text("Agregar al carrito")
        }
    }
}

@Composable
private fun AsistenteBanner(onAbrir: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(28.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Asistente de la cafetería", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "¿No sabes qué pedir? Pregunta por tu presupuesto, tiempo o forma de pago.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Spacer(Modifier.width(8.dp))
            Button(onClick = onAbrir) { Text("Preguntar") }
        }
    }
}

@Composable
private fun PromocionesSection(vm: ComedorViewModel, onPromoClick: (PromocionDto) -> Unit) {
    when (val estado = vm.promociones) {
        is UiState.Loading -> RowProgress("Cargando promociones...")
        is UiState.Failure -> InlineError(estado.message) { vm.recargarPromociones() }
        is UiState.Success -> {
            if (estado.data.isEmpty()) {
                Text(
                    text = "No hay promociones activas por ahora.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Promociones", style = MaterialTheme.typography.titleLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(estado.data, key = { it.id }) { promo ->
                            PromoCard(promo, onClick = { onPromoClick(promo) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PromoCard(promo: PromocionDto, onClick: () -> Unit) {
    Card(modifier = Modifier.width(270.dp).clickable(onClick = onClick)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.LocalFireDepartment,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "PROMOCIÓN",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = promo.titulo,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (promo.descripcion.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = promo.descripcion,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (promo.componentes.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = promo.componentes.joinToString(", ") { "${it.nombreProducto} x${it.cantidad}" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = promo.precioCombo.aMoneda(),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                if (promo.ahorro > 0.0) {
                    Text(
                        text = "Ahorras ${promo.ahorro.aMoneda()}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }
            promo.vigenteHasta?.let {
                Text(
                    text = "Vigente hasta ${it.fechaCorta()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Toca para ver el detalle",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoriasSection(vm: ComedorViewModel) {
    when (val estado = vm.categorias) {
        is UiState.Loading -> RowProgress("Cargando categorías...")
        is UiState.Failure -> InlineError(estado.message) { vm.recargarCategorias() }
        is UiState.Success -> {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item(key = "todas") {
                    FilterChip(
                        selected = vm.categoriaSeleccionada == null,
                        onClick = { vm.seleccionarCategoria(null) },
                        label = { Text("Todas") },
                    )
                }
                items(estado.data, key = { it.id }) { categoria ->
                    FilterChip(
                        selected = vm.categoriaSeleccionada == categoria.id,
                        onClick = { vm.seleccionarCategoria(categoria.id) },
                        label = { Text(categoria.nombre) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ProductoCard(
    producto: ProductoDto,
    icono: ImageVector,
    onVerDetalle: () -> Unit,
    onAgregar: () -> Unit,
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onVerDetalle),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(60.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icono,
                        contentDescription = null,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = producto.nombre,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (producto.descripcion.isNotBlank()) {
                    Text(
                        text = producto.descripcion,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = producto.precio.aMoneda(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                    producto.calificacionPromedio?.let { calificacion ->
                        Spacer(Modifier.width(10.dp))
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = calificacion.toString(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    TiempoPreparacionBadge(tiempo = producto.tiempoPreparacion, compacto = true)
                    if (producto.empaquetado) {
                        Text(
                            text = "Para llevar",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                }
                if (!producto.disponible) {
                    Text(
                        text = "Agotado",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            FilledIconButton(
                onClick = onAgregar,
                enabled = producto.disponible,
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = "Agregar ${producto.nombre} al carrito",
                )
            }
        }
    }
}

@Composable
private fun RowProgress(mensaje: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        Spacer(Modifier.width(10.dp))
        Text(
            text = mensaje,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun InlineError(mensaje: String, onReintentar: () -> Unit) {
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
            Text(mensaje, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            TextButton(onClick = onReintentar) { Text("Reintentar") }
        }
    }
}

fun iconoParaCategoria(nombre: String): ImageVector = when (nombre.trim().lowercase()) {
    "tienda" -> Icons.Filled.ShoppingCart
    "bebidas" -> Icons.Filled.Star // fallback seguro; visualmente distinto
    else -> Icons.Filled.Fastfood
}
