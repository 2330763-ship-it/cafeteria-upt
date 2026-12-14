package comedorapp.data.local

import comedorapp.data.local.entity.CategoriaEntity
import comedorapp.data.local.entity.PedidoEntity
import comedorapp.data.local.entity.PedidoProductoEntity
import comedorapp.data.local.entity.PedidoPromocionComponenteEntity
import comedorapp.data.local.entity.PedidoPromocionEntity
import comedorapp.data.local.entity.ProductoEntity
import comedorapp.data.local.entity.PromocionComponenteEntity
import comedorapp.data.local.entity.PromocionEntity
import comedorapp.data.local.entity.UsuarioEntity
import comedorapp.shared.CategoriaDto
import comedorapp.shared.EstadoPedido
import comedorapp.shared.LlegadaDto
import comedorapp.shared.PedidoDto
import comedorapp.shared.PedidoProductoDto
import comedorapp.shared.PedidoPromocionDto
import comedorapp.shared.ProductoDto
import comedorapp.shared.PromocionComponenteDto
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
    id = id,
    titulo = titulo,
    descripcion = descripcion,
    precioCombo = precioCombo,
    vigenteHasta = vigenteHasta,
    activa = activa,
    precioNormalTotal = precioNormalTotal,
    ahorro = ahorro,
)

fun PromocionDto.toComponenteEntities(): List<PromocionComponenteEntity> = componentes.map {
    PromocionComponenteEntity(
        promocionId = id,
        productoId = it.productoId,
        nombreProducto = it.nombreProducto,
        cantidad = it.cantidad,
        precioUnitario = it.precioUnitario,
        tiempoPreparacion = it.tiempoPreparacion.name,
        empaquetado = it.empaquetado,
        disponible = it.disponible,
        stock = it.stock,
    )
}

fun PromocionComponenteEntity.toDto() = PromocionComponenteDto(
    productoId = productoId,
    nombreProducto = nombreProducto,
    cantidad = cantidad,
    precioUnitario = precioUnitario,
    tiempoPreparacion = runCatching { TiempoPreparacion.valueOf(tiempoPreparacion) }.getOrDefault(TiempoPreparacion.INMEDIATO),
    empaquetado = empaquetado,
    disponible = disponible,
    stock = stock,
)

fun PromocionEntity.toDto(componentes: List<PromocionComponenteEntity> = emptyList()) = PromocionDto(
    id = id,
    titulo = titulo,
    descripcion = descripcion,
    precioCombo = precioCombo,
    vigenteHasta = vigenteHasta,
    activa = activa,
    componentes = componentes.map { it.toDto() },
    precioNormalTotal = precioNormalTotal,
    ahorro = ahorro,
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

fun PedidoDto.toPromocionEntities(): List<PedidoPromocionEntity> = promociones.map {
    PedidoPromocionEntity(
        pedidoId = id,
        promocionId = it.promocionId,
        nombrePromocion = it.nombrePromocion,
        cantidad = it.cantidad,
        precioUnitario = it.precioUnitario,
    )
}

fun PedidoDto.toPromocionComponenteEntities(): List<PedidoPromocionComponenteEntity> = promociones.flatMap { promo ->
    promo.componentes.map { comp ->
        PedidoPromocionComponenteEntity(
            pedidoId = id,
            promocionId = promo.promocionId,
            productoId = comp.productoId,
            nombreProducto = comp.nombreProducto,
            cantidad = comp.cantidad,
            precioUnitario = comp.precioUnitario,
            tiempoPreparacion = comp.tiempoPreparacion.name,
        )
    }
}

fun PedidoEntity.toDto(
    items: List<PedidoProductoEntity>,
    promociones: List<PedidoPromocionDto> = emptyList(),
) = PedidoDto(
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
    promociones = promociones,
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
