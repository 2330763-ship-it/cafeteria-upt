package comedorapp.ui.producto

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Fastfood
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import comedorapp.models.aMoneda
import comedorapp.models.fechaCorta
import comedorapp.platform.PlatformBackHandler
import comedorapp.shared.ResenaDto
import comedorapp.shared.ResenasProductoDto
import comedorapp.shared.ProductoDto
import comedorapp.ui.ComedorViewModel
import comedorapp.ui.components.TiempoPreparacionBadge
import kotlin.math.roundToInt

/**
 * Detalle de un producto con selector de cantidad y acción para agregarlo al carrito.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductoDetalleScreen(
    producto: ProductoDto,
    vm: ComedorViewModel,
    onBack: () -> Unit,
) {
    PlatformBackHandler(onBack = onBack)
    var cantidad by remember { mutableStateOf(1) }
    var agregado by remember { mutableStateOf(false) }
    val maximo = if (producto.stock > 0) producto.stock else Int.MAX_VALUE

    LaunchedEffect(producto.id) { vm.cargarResenas(producto.id) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Detalle del producto") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Regresar")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.fillMaxWidth().height(170.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Fastfood,
                        contentDescription = null,
                        modifier = Modifier.size(76.dp),
                    )
                }
            }

            Text(text = producto.nombre, style = MaterialTheme.typography.headlineMedium)

            if (producto.descripcion.isNotBlank()) {
                Text(
                    text = producto.descripcion,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = producto.precio.aMoneda(),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
                producto.calificacionPromedio?.let { calificacion ->
                    Spacer(Modifier.width(12.dp))
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = calificacion.toString(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (producto.empaquetado) {
                    Etiqueta("Para llevar")
                }
                Etiqueta(
                    texto = if (producto.disponible) "Disponible" else "Agotado",
                    error = !producto.disponible,
                )
                if (producto.stock > 0) {
                    Etiqueta("Stock: ${producto.stock}")
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Tiempo de preparación:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TiempoPreparacionBadge(tiempo = producto.tiempoPreparacion)
            }

            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Cantidad",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    FilledTonalIconButton(
                        onClick = { if (cantidad > 1) cantidad-- },
                        enabled = cantidad > 1,
                    ) {
                        Icon(Icons.Filled.Remove, contentDescription = "Quitar una unidad")
                    }
                    Text(
                        text = cantidad.toString(),
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(48.dp),
                    )
                    FilledTonalIconButton(
                        onClick = { if (cantidad < maximo) cantidad++ },
                        enabled = cantidad < maximo,
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Agregar una unidad")
                    }
                }
            }

            Text(
                text = "Subtotal: ${(producto.precio * cantidad).aMoneda()}",
                style = MaterialTheme.typography.titleMedium,
            )

            vm.carritoError?.let { mensaje ->
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = mensaje,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            Button(
                onClick = {
                    vm.agregarAlCarrito(producto, cantidad)
                    agregado = vm.carritoError == null
                },
                enabled = producto.disponible,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Agregar al carrito")
            }

            if (agregado) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Agregado al carrito",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }

            ResenasSection(producto = producto, vm = vm)
        }
    }
}

@Composable
private fun ResenasSection(producto: ProductoDto, vm: ComedorViewModel) {
    val resumen = vm.resenasProducto
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HorizontalDivider()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Reseñas",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            if (resumen != null && resumen.total > 0) {
                Text(
                    text = if (resumen.total == 1) "1 reseña" else "${resumen.total} reseñas",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        when {
            resumen == null && vm.resenasCargando -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Text("Cargando reseñas…", style = MaterialTheme.typography.bodySmall)
            }

            resumen == null && vm.resenasError != null -> ErrorResena(vm.resenasError!!) {
                vm.cargarResenas(producto.id)
            }

            resumen == null -> Unit

            resumen.total == 0 -> EstadoVacioResenas()

            else -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = textoPromedio(resumen.promedio),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Estrellas(resumen.promedio.roundToInt().coerceIn(0, 5), 20.dp)
                }
                resumen.resenas.forEach { resena ->
                    ResenaItem(resena)
                }
            }
        }

        if (resumen != null && resumen.puedeResenar) {
            FormularioResena(productoId = producto.id, resumen = resumen, vm = vm)
        }
    }
}

@Composable
private fun EstadoVacioResenas() {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Outlined.StarBorder, contentDescription = null, modifier = Modifier.size(36.dp))
            Text("Aún no hay reseñas", style = MaterialTheme.typography.titleSmall)
            Text(
                text = "Sé el primero en calificar este producto cuando lo hayas recibido.",
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun ResenaItem(resena: ResenaDto) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = resena.nombreUsuario ?: "Estudiante",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Estrellas(resena.calificacion, 14.dp)
        }
        if (resena.comentario.isNotBlank()) {
            Text(resena.comentario, style = MaterialTheme.typography.bodyMedium)
        }
        resena.fecha?.let {
            Text(
                text = it.fechaCorta(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FormularioResena(
    productoId: Int,
    resumen: ResenasProductoDto,
    vm: ComedorViewModel,
) {
    var calificacion by remember(resumen.miResena?.id) {
        mutableIntStateOf(resumen.miResena?.calificacion ?: 0)
    }
    var comentario by remember(resumen.miResena?.id) {
        mutableStateOf(resumen.miResena?.comentario ?: "")
    }

    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = if (resumen.miResena == null) "Califica este producto" else "Edita tu reseña",
                style = MaterialTheme.typography.titleMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                (1..5).forEach { estrella ->
                    IconButton(onClick = { calificacion = estrella }) {
                        Icon(
                            imageVector = if (estrella <= calificacion) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = "$estrella estrellas",
                            tint = if (estrella <= calificacion) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }
            OutlinedTextField(
                value = comentario,
                onValueChange = {
                    comentario = it.take(300)
                    if (vm.resenasError != null) vm.limpiarMensajeResena()
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Comentario (opcional)") },
                supportingText = { Text("${comentario.length}/300") },
                minLines = 2,
                maxLines = 4,
                enabled = !vm.resenaEnviando,
            )
            Button(
                onClick = { vm.enviarResena(productoId, calificacion, comentario) },
                enabled = calificacion in 1..5 && !vm.resenaEnviando,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (vm.resenaEnviando) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    when {
                        vm.resenaEnviando -> "Guardando…"
                        resumen.miResena == null -> "Publicar reseña"
                        else -> "Actualizar reseña"
                    },
                )
            }
            vm.resenasError?.let { mensaje ->
                Text(
                    text = mensaje,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            vm.resenaMensaje?.let { mensaje ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = mensaje,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { vm.limpiarMensajeResena() }) { Text("OK") }
                }
            }
        }
    }
}

@Composable
private fun ErrorResena(mensaje: String, onReintentar: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(mensaje, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        TextButton(onClick = onReintentar) { Text("Reintentar") }
    }
}

@Composable
private fun Estrellas(cantidad: Int, tamano: androidx.compose.ui.unit.Dp) {
    Row {
        (1..5).forEach { indice ->
            Icon(
                imageVector = if (indice <= cantidad) Icons.Filled.Star else Icons.Outlined.StarBorder,
                contentDescription = null,
                tint = if (indice <= cantidad) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(tamano),
            )
        }
    }
}

/** Promedio con un decimal sin depender de APIs de formato de la plataforma. */
private fun textoPromedio(promedio: Double): String {
    val decima = (promedio * 10).roundToInt()
    return "${decima / 10}.${decima % 10}"
}

@Composable
private fun Etiqueta(texto: String, error: Boolean = false) {
    val contenedor = if (error) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val contenido = if (error) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }
    Surface(
        color = contenedor,
        contentColor = contenido,
        shape = MaterialTheme.shapes.small,
    ) {
        Text(
            text = texto,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}
