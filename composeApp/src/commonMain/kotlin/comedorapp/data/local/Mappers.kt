package comedorapp.data.local

import comedorapp.data.local.entity.CategoriaEntity
import comedorapp.data.local.entity.PedidoEntity
import comedorapp.data.local.entity.PedidoProductoEntity
import comedorapp.data.local.entity.ProductoEntity
import comedorapp.data.local.entity.PromocionEntity
import comedorapp.data.local.entity.UsuarioEntity
import comedorapp.shared.CategoriaDto
import comedorapp.shared.EstadoPedido
import comedorapp.shared.LlegadaDto
import comedorapp.shared.PedidoDto
import comedorapp.shared.PedidoProductoDto
import comedorapp.shared.ProductoDto
import comedorapp.shared.PromocionDto
import comedorapp.shared.ReputacionEstado
import comedorapp.shared.Rol
import comedorapp.shared.TiempoPreparacion
import comedorapp.shared.UsuarioDto

fun ProductoDto.toEntity() = ProductoEntity(
    id = id,
    categoriaId = categoriaId,
    nombre = nombre,
    descripcion = descripcion,
    precio = precio,
    disponible = disponible,
    empaquetado = empaquetado,
    imagenUrl = imagenUrl,
    stock = stock,
    calificacionPromedio = calificacionPromedio,
    tiempoPreparacion = tiempoPreparacion.name,
)

fun ProductoEntity.toDto() = ProductoDto(
    id = id,
    categoriaId = categoriaId,
    nombre = nombre,
    descripcion = descripcion,
    precio = precio,
    disponible = disponible,
    empaquetado = empaquetado,
    imagenUrl = imagenUrl,
    stock = stock,
    calificacionPromedio = calificacionPromedio,
    tiempoPreparacion = runCatching { TiempoPreparacion.valueOf(tiempoPreparacion) }.getOrDefault(TiempoPreparacion.INMEDIATO),
)

fun CategoriaDto.toEntity() = CategoriaEntity(id = id, nombre = nombre)
fun CategoriaEntity.toDto() = CategoriaDto(id = id, nombre = nombre)

fun PromocionDto.toEntity() = PromocionEntity(
    id = id, titulo = titulo, descripcion = descripcion, precioCombo = precioCombo, vigenteHasta = vigenteHasta, activa = activa
)
fun PromocionEntity.toDto() = PromocionDto(
    id = id, titulo = titulo, descripcion = descripcion, precioCombo = precioCombo, vigenteHasta = vigenteHasta, activa = activa
)

fun UsuarioDto.toEntity() = UsuarioEntity(
    id = id, nombre = nombre, correo = correo, rol = rol.name, reputacionEstado = reputacionEstado.name, restringidoHasta = restringidoHasta
)
fun UsuarioEntity.toDto() = UsuarioDto(
    id = id,
    nombre = nombre,
    correo = correo,
    rol = runCatching { Rol.valueOf(rol) }.getOrDefault(Rol.ESTUDIANTE),
    reputacionEstado = runCatching { ReputacionEstado.valueOf(reputacionEstado) }.getOrDefault(ReputacionEstado.NORMAL),
    restringidoHasta = restringidoHasta,
)

fun PedidoDto.toEntity() = PedidoEntity(
    id = id,
    usuarioId = usuarioId,
    nombreUsuario = nombreUsuario,
    estado = estado.name,
    total = total,
    horaRecogida = horaRecogida,
    codigoQr = codigoQr,
    creadoEn = creadoEn,
    confirmadoEn = confirmadoEn,
    confirmacionExpiraEn = confirmacionExpiraEn,
    limiteRecogida = limiteRecogida,
    entregadoEn = entregadoEn,
    llegadaLatitud = llegada?.latitud,
    llegadaLongitud = llegada?.longitud,
    llegadaDistancia = llegada?.distanciaMetros,
    llegadaFecha = llegada?.fecha,
    mensajesNoLeidos = mensajesNoLeidos,
)

fun PedidoDto.toItemEntities(): List<PedidoProductoEntity> = items.map {
    PedidoProductoEntity(
        pedidoId = id,
        productoId = it.productoId,
        nombreProducto = it.nombreProducto,
        cantidad = it.cantidad,
        precioUnitario = it.precioUnitario,
        tiempoPreparacion = it.tiempoPreparacion.name,
    )
}

fun PedidoEntity.toDto(items: List<PedidoProductoEntity>) = PedidoDto(
    id = id,
    usuarioId = usuarioId,
    nombreUsuario = nombreUsuario,
    estado = runCatching { EstadoPedido.valueOf(estado) }.getOrDefault(EstadoPedido.PENDIENTE_CONFIRMACION),
    total = total,
    horaRecogida = horaRecogida,
    codigoQr = codigoQr,
    creadoEn = creadoEn,
    confirmadoEn = confirmadoEn,
    confirmacionExpiraEn = confirmacionExpiraEn,
    limiteRecogida = limiteRecogida,
    entregadoEn = entregadoEn,
    items = items.map {
        PedidoProductoDto(
            productoId = it.productoId,
            nombreProducto = it.nombreProducto,
            cantidad = it.cantidad,
            precioUnitario = it.precioUnitario,
            tiempoPreparacion = runCatching { TiempoPreparacion.valueOf(it.tiempoPreparacion) }.getOrDefault(TiempoPreparacion.INMEDIATO),
        )
    },
    llegada = if (llegadaLatitud != null && llegadaLongitud != null) {
        LlegadaDto(
            latitud = llegadaLatitud,
            longitud = llegadaLongitud,
            distanciaMetros = llegadaDistancia ?: 0.0,
            fecha = llegadaFecha,
        )
    } else {
        null
    },
    mensajesNoLeidos = mensajesNoLeidos,
)
