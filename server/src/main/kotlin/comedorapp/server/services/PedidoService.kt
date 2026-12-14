package comedorapp.server.services

import comedorapp.server.auth.ApiException
import comedorapp.server.config.AppConfig
import comedorapp.server.db.DatabaseFactory.dbQuery
import comedorapp.server.db.tables.*
import comedorapp.server.push.PedidoNotificaciones
import comedorapp.server.push.SinNotificaciones
import comedorapp.shared.*
import io.ktor.http.*
import kotlinx.datetime.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import java.math.BigDecimal
import java.util.UUID
import kotlin.math.roundToInt

class PedidoService(
    private val config: AppConfig,
    private val reputacionService: ReputacionService,
    private val notificaciones: PedidoNotificaciones = SinNotificaciones,
    private val reloj: () -> Instant = { Clock.System.now() },
) {

    suspend fun crearPedido(usuarioId: Int, req: CrearPedidoRequest): PedidoDto {
        if (req.items.isEmpty() && req.promociones.isEmpty()) {
            throw ApiException(HttpStatusCode.BadRequest, "El pedido debe tener al menos un producto o promoción", "EMPTY_ORDER")
        }

        val ahora = ahoraUtc()
        // Verifica reputación/restricción (también aplica recuperación).
        reputacionService.asegurarPuedePedir(usuarioId, ahora)

        val horaRecogida = req.horaRecogida?.let { parseDateTime(it) }

        val pedido = dbQuery {
            val usuario = UsuariosTable.selectAll().where { UsuariosTable.id eq usuarioId }.singleOrNull()
                ?: throw ApiException(HttpStatusCode.NotFound, "Usuario no encontrado", "USER_NOT_FOUND")

            // Consolidar items y promociones por id
            val cantidades = req.items.groupBy { it.productoId }
                .mapValues { (_, list) -> list.sumOf { it.cantidad } }
            val cantidadesPromo = req.promociones.groupBy { it.promocionId }
                .mapValues { (_, list) -> list.sumOf { it.cantidad } }

            if (cantidades.any { it.value <= 0 } || cantidadesPromo.any { it.value <= 0 }) {
                throw ApiException(HttpStatusCode.BadRequest, "La cantidad debe ser mayor a 0", "INVALID_QUANTITY")
            }

            val promoRows = if (cantidadesPromo.isNotEmpty()) {
                PromocionesTable.selectAll()
                    .where { PromocionesTable.id inList cantidadesPromo.keys.toList() }
                    .associateBy { it[PromocionesTable.id] }
            } else {
                emptyMap()
            }
            if (promoRows.size != cantidadesPromo.size) {
                throw ApiException(HttpStatusCode.BadRequest, "Una o más promociones no existen", "PROMOTION_NOT_FOUND")
            }

            data class ComponentePromo(val productoId: Int, val cantidad: Int)
            val promocionesValidadas = mutableMapOf<Int, Pair<ResultRow, List<ComponentePromo>>>()
            cantidadesPromo.forEach { (promoId, _) ->
                val promo = promoRows[promoId]!!
                val titulo = promo[PromocionesTable.titulo]
                if (!promo[PromocionesTable.activa]) {
                    throw ApiException(HttpStatusCode.BadRequest, "La promoción '$titulo' no está activa", "PROMOTION_INACTIVE")
                }
                val vigenteHasta = promo[PromocionesTable.vigenteHasta]
                if (vigenteHasta != null && vigenteHasta <= ahora) {
                    throw ApiException(HttpStatusCode.BadRequest, "La promoción '$titulo' está vencida", "PROMOTION_EXPIRED")
                }
                val componentes = PromocionProductosTable.selectAll()
                    .where { PromocionProductosTable.promocionId eq promoId }
                    .map { ComponentePromo(it[PromocionProductosTable.productoId], it[PromocionProductosTable.cantidad]) }
                if (componentes.isEmpty()) {
                    throw ApiException(
                        HttpStatusCode.BadRequest,
                        "La promoción '$titulo' no tiene productos configurados",
                        "PROMOTION_WITHOUT_PRODUCTS",
                    )
                }
                promocionesValidadas[promoId] = promo to componentes
            }

            // Cantidad total necesaria por producto (productos directos + componentes de combos).
            val cantidadesProducto = mutableMapOf<Int, Int>()
            cantidades.forEach { (productoId, cantidad) ->
                cantidadesProducto[productoId] = (cantidadesProducto[productoId] ?: 0) + cantidad
            }
            promocionesValidadas.forEach { (promoId, par) ->
                val promoQty = cantidadesPromo[promoId]!!
                par.second.forEach { comp ->
                    cantidadesProducto[comp.productoId] =
                        (cantidadesProducto[comp.productoId] ?: 0) + comp.cantidad * promoQty
                }
            }

            val productoRows = if (cantidadesProducto.isNotEmpty()) {
                ProductosTable.selectAll()
                    .where { ProductosTable.id inList cantidadesProducto.keys.toList() }
                    .associateBy { it[ProductosTable.id] }
            } else {
                emptyMap()
            }
            if (productoRows.size != cantidadesProducto.size) {
                throw ApiException(HttpStatusCode.BadRequest, "Uno o más productos no existen", "PRODUCT_NOT_FOUND")
            }

            cantidadesProducto.forEach { (productoId, cantidadNecesaria) ->
                val p = productoRows[productoId]!!
                if (!p[ProductosTable.disponible]) {
                    throw ApiException(HttpStatusCode.BadRequest, "El producto '${p[ProductosTable.nombre]}' no está disponible", "PRODUCT_UNAVAILABLE")
                }
                if (p[ProductosTable.stock] < cantidadNecesaria) {
                    throw ApiException(HttpStatusCode.BadRequest, "Stock insuficiente para '${p[ProductosTable.nombre]}'", "INSUFFICIENT_STOCK")
                }
            }

            var total = BigDecimal.ZERO
            cantidades.forEach { (productoId, cantidad) ->
                val p = productoRows[productoId]!!
                total = total + p[ProductosTable.precio].multiply(BigDecimal.valueOf(cantidad.toLong()))
            }
            promocionesValidadas.forEach { (promoId, par) ->
                val promoQty = cantidadesPromo[promoId]!!
                total = total + par.first[PromocionesTable.precioCombo].multiply(BigDecimal.valueOf(promoQty.toLong()))
            }

            val codigoQr = "PED-${UUID.randomUUID()}"
            val pedidoId = PedidosTable.insert {
                it[PedidosTable.usuarioId] = usuarioId
                it[estado] = EstadoPedido.PENDIENTE_CONFIRMACION
                it[PedidosTable.total] = total
                it[PedidosTable.horaRecogida] = horaRecogida
                it[PedidosTable.codigoQr] = codigoQr
                it[creadoEn] = ahora
            } get PedidosTable.id

            cantidadesProducto.forEach { (productoId, cantidad) ->
                val p = productoRows[productoId]!!
                PedidoProductosTable.insert {
                    it[PedidoProductosTable.pedidoId] = pedidoId
                    it[PedidoProductosTable.productoId] = productoId
                    it[PedidoProductosTable.cantidad] = cantidad
                    it[precio] = p[ProductosTable.precio]
                }
                // Descontar stock
                ProductosTable.update({ ProductosTable.id eq productoId }) {
                    with(SqlExpressionBuilder) {
                        it.update(stock, stock - cantidad)
                    }
                }
            }

            promocionesValidadas.forEach { (promoId, par) ->
                val promoQty = cantidadesPromo[promoId]!!
                PedidoPromocionesTable.insert {
                    it[PedidoPromocionesTable.pedidoId] = pedidoId
                    it[PedidoPromocionesTable.promocionId] = promoId
                    it[PedidoPromocionesTable.cantidad] = promoQty
                    it[precio] = par.first[PromocionesTable.precioCombo]
                }
            }

            obtenerPedidoRow(pedidoId, usuario[UsuariosTable.nombre], usuarioId, false)
        }
        notificaciones.pedidoCreado(pedido)
        return pedido
    }

    suspend fun listarMisPedidos(usuarioId: Int): List<PedidoDto> = dbQuery {
        val usuario = UsuariosTable.selectAll().where { UsuariosTable.id eq usuarioId }.singleOrNull()
        val nombre = usuario?.get(UsuariosTable.nombre)
        PedidosTable.selectAll()
            .where { PedidosTable.usuarioId eq usuarioId }
            .orderBy(PedidosTable.creadoEn, SortOrder.DESC)
            .map { mapPedido(it, nombre, usuarioId, false) }
    }

    suspend fun obtenerPedido(usuarioId: Int, rol: Rol, pedidoId: Int): PedidoDto = dbQuery {
        val row = PedidosTable.selectAll().where { PedidosTable.id eq pedidoId }.singleOrNull()
            ?: throw ApiException(HttpStatusCode.NotFound, "Pedido no encontrado", "ORDER_NOT_FOUND")
        if (rol != Rol.EMPLEADO && row[PedidosTable.usuarioId] != usuarioId) {
            throw ApiException(HttpStatusCode.Forbidden, "No puedes ver este pedido", "FORBIDDEN")
        }
        val nombre = UsuariosTable.selectAll().where { UsuariosTable.id eq row[PedidosTable.usuarioId] }
            .singleOrNull()?.get(UsuariosTable.nombre)
        mapPedido(row, nombre, usuarioId, rol == Rol.EMPLEADO)
    }

    suspend fun confirmarPedido(usuarioId: Int, pedidoId: Int): PedidoDto {
        val ahora = ahoraUtc()
        var cancelado: PedidoDto? = null
        val confirmado = dbQuery {
            val row = PedidosTable.selectAll().where { PedidosTable.id eq pedidoId }.singleOrNull()
                ?: throw ApiException(HttpStatusCode.NotFound, "Pedido no encontrado", "ORDER_NOT_FOUND")
            if (row[PedidosTable.usuarioId] != usuarioId) {
                throw ApiException(HttpStatusCode.Forbidden, "No puedes confirmar este pedido", "FORBIDDEN")
            }
            if (row[PedidosTable.estado] != EstadoPedido.PENDIENTE_CONFIRMACION) {
                throw ApiException(HttpStatusCode.Conflict, "El pedido no está pendiente de confirmación", "INVALID_STATE")
            }
            val creado = row[PedidosTable.creadoEn]
            val limiteConfirmacion = creado.toInstantUtc().plus(config.confirmacionMinutos, DateTimeUnit.MINUTE, TimeZone.UTC).toLocalDateTimeUtc()
            if (ahora > limiteConfirmacion) {
                // Expiró la ventana de confirmación: se cancela y afecta la reputación.
                PedidosTable.update({ PedidosTable.id eq pedidoId }) {
                    it[estado] = EstadoPedido.CANCELADO
                }
                val nombre = UsuariosTable.selectAll().where { UsuariosTable.id eq usuarioId }
                    .singleOrNull()?.get(UsuariosTable.nombre)
                cancelado = obtenerPedidoRow(pedidoId, nombre, usuarioId, false)
                return@dbQuery null
            }

            PedidosTable.update({ PedidosTable.id eq pedidoId }) {
                it[estado] = EstadoPedido.EN_PREPARACION
                it[confirmadoEn] = ahora
            }
            val nombre = UsuariosTable.selectAll().where { UsuariosTable.id eq usuarioId }.singleOrNull()?.get(UsuariosTable.nombre)
            obtenerPedidoRow(pedidoId, nombre, usuarioId, false)
        }

        val pedidoCancelado = cancelado
        if (pedidoCancelado != null) {
            val estado = reputacionService.registrarIncumplimiento(usuarioId, pedidoId, ahora)
            notificaciones.canceladoSinConfirmar(pedidoCancelado, estado)
            throw ApiException(
                HttpStatusCode.Conflict,
                "El tiempo de confirmación expiró (${config.confirmacionMinutos} minutos). El pedido fue cancelado.",
                "CONFIRMATION_EXPIRED",
            )
        }

        val pedido = confirmado ?: throw ApiException(HttpStatusCode.Conflict, "No se pudo confirmar el pedido", "INVALID_STATE")
        notificaciones.pedidoConfirmado(pedido)
        return pedido
    }

    suspend fun cancelarPedido(usuarioId: Int, pedidoId: Int): PedidoDto = dbQuery {
        val row = PedidosTable.selectAll().where { PedidosTable.id eq pedidoId }.singleOrNull()
            ?: throw ApiException(HttpStatusCode.NotFound, "Pedido no encontrado", "ORDER_NOT_FOUND")
        if (row[PedidosTable.usuarioId] != usuarioId) {
            throw ApiException(HttpStatusCode.Forbidden, "No puedes cancelar este pedido", "FORBIDDEN")
        }
        val estado = row[PedidosTable.estado]
        if (estado != EstadoPedido.PENDIENTE_CONFIRMACION && estado != EstadoPedido.EN_PREPARACION) {
            throw ApiException(HttpStatusCode.Conflict, "Solo se puede cancelar un pedido pendiente o en preparación", "INVALID_STATE")
        }
        // Devolver stock
        devolverStock(pedidoId)
        PedidosTable.update({ PedidosTable.id eq pedidoId }) {
            it[PedidosTable.estado] = EstadoPedido.CANCELADO
        }
        val nombre = UsuariosTable.selectAll().where { UsuariosTable.id eq usuarioId }.singleOrNull()?.get(UsuariosTable.nombre)
        obtenerPedidoRow(pedidoId, nombre, usuarioId, false)
    }

    suspend fun marcarLlegue(usuarioId: Int, pedidoId: Int, req: LlegadaRequest): PedidoDto {
        if (req.latitud !in -90.0..90.0 || req.longitud !in -180.0..180.0) {
            throw ApiException(HttpStatusCode.BadRequest, "Coordenadas inválidas", "VALIDATION_ERROR")
        }

        val ahora = ahoraUtc()
        val (pedido, esNueva) = dbQuery {
            val row = PedidosTable.selectAll().where { PedidosTable.id eq pedidoId }.singleOrNull()
                ?: throw ApiException(HttpStatusCode.NotFound, "Pedido no encontrado", "ORDER_NOT_FOUND")
            if (row[PedidosTable.usuarioId] != usuarioId) {
                throw ApiException(HttpStatusCode.Forbidden, "No puedes modificar este pedido", "FORBIDDEN")
            }
            val estado = row[PedidosTable.estado]
            if (estado != EstadoPedido.EN_PREPARACION && estado != EstadoPedido.LISTO) {
                throw ApiException(
                    HttpStatusCode.Conflict,
                    "Solo puedes marcar 'Ya llegué' cuando el pedido esté en preparación o listo",
                    "INVALID_STATE",
                )
            }

            val yaExiste = LlegadasTable.selectAll()
                .where { LlegadasTable.pedidoId eq pedidoId }
                .any()
            var nueva = false
            if (!yaExiste) {
                // El servidor nunca confía en la validación del cliente: recalcula la distancia.
                val distancia = Geo.distanciaMetros(
                    config.cafeteriaLat,
                    config.cafeteriaLng,
                    req.latitud,
                    req.longitud,
                )
                if (distancia > config.cafeteriaRadiusMeters) {
                    val distanciaAprox = distancia.roundToInt()
                    val radioAprox = config.cafeteriaRadiusMeters.roundToInt()
                    throw ApiException(
                        HttpStatusCode.UnprocessableEntity,
                        "Aún estás a $distanciaAprox m de la cafetería (el radio permitido es de $radioAprox m).",
                        "FUERA_DE_RANGO",
                    )
                }
                LlegadasTable.insert {
                    it[LlegadasTable.pedidoId] = pedidoId
                    it[latitud] = req.latitud
                    it[longitud] = req.longitud
                    it[LlegadasTable.distancia] = distancia
                    it[fecha] = ahora
                }
                nueva = true
            }

            val nombre = UsuariosTable.selectAll().where { UsuariosTable.id eq usuarioId }
                .singleOrNull()?.get(UsuariosTable.nombre)
            obtenerPedidoRow(pedidoId, nombre, usuarioId, false) to nueva
        }

        // El servicio deduplica por pedido/tipo en notificaciones_enviadas.
        if (esNueva) notificaciones.estudianteLlego(pedido)
        return pedido
    }

    // ---- Empleado ----

    /** Lista pedidos de uno o varios estados; `null` o vacío devuelve todos. */
    suspend fun listarPedidosPorEstados(estados: List<EstadoPedido>?, viewerId: Int = 0): List<PedidoDto> = dbQuery {
        val query = if (estados.isNullOrEmpty()) {
            PedidosTable.selectAll()
        } else {
            PedidosTable.selectAll().where { PedidosTable.estado inList estados }
        }
        val usuarios = UsuariosTable.selectAll().associate { it[UsuariosTable.id] to it[UsuariosTable.nombre] }
        query.orderBy(PedidosTable.creadoEn, SortOrder.DESC)
            .map { mapPedido(it, usuarios[it[PedidosTable.usuarioId]], viewerId, true) }
    }

    /**
     * Números del día para el panel web. "Hoy" se calcula en la zona horaria de
     * la cafetería (America/Mexico_City), aunque la BD guarde UTC.
     */
    suspend fun resumenDelDia(ahora: () -> Instant = reloj): ResumenEmpleadoDto = dbQuery {
        val zona = TimeZone.of("America/Mexico_City")
        val instante = ahora()
        val hoy = instante.toLocalDateTime(zona).date
        val inicioUtc = hoy.atStartOfDayIn(zona).toLocalDateTime(TimeZone.UTC)
        val finUtc = hoy.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zona).toLocalDateTime(TimeZone.UTC)

        val pedidosHoy = PedidosTable.selectAll().where {
            (PedidosTable.creadoEn greaterEq inicioUtc) and (PedidosTable.creadoEn less finUtc)
        }.toList()
        val conteos = pedidosHoy.groupingBy { it[PedidosTable.estado] }.eachCount()
        val porEstado = EstadoPedido.entries.associate { estado ->
            estado.name to (conteos[estado] ?: 0)
        }

        val entregadosHoy = PedidosTable.selectAll().where {
            (PedidosTable.estado eq EstadoPedido.ENTREGADO) and PedidosTable.entregadoEn.isNotNull()
        }.toList().filter { row ->
            val entregadoEn = row[PedidosTable.entregadoEn] ?: return@filter false
            entregadoEn >= inicioUtc && entregadoEn < finUtc
        }

        val tiempos = entregadosHoy.mapNotNull { row ->
            val confirmadoEn = row[PedidosTable.confirmadoEn] ?: return@mapNotNull null
            val entregadoEn = row[PedidosTable.entregadoEn] ?: return@mapNotNull null
            (entregadoEn.toInstantUtc() - confirmadoEn.toInstantUtc()).inWholeMinutes.toDouble()
        }
        val promedio = if (tiempos.isEmpty()) {
            null
        } else {
            (tiempos.average() * 10).roundToInt() / 10.0
        }

        ResumenEmpleadoDto(
            fecha = hoy.toString(),
            porEstado = porEstado,
            totalEfectivo = entregadosHoy.sumOf { it[PedidosTable.total].toDouble() },
            entregados = entregadosHoy.size,
            noRecogidos = porEstado[EstadoPedido.NO_RECOGIDO.name] ?: 0,
            promedioConfirmacionAEntregaMinutos = promedio,
            actualizadoEn = instante.toString(),
        )
    }

    suspend fun cambiarEstado(empleadoId: Int, pedidoId: Int, nuevoEstado: EstadoPedido): PedidoDto {
        val ahora = ahoraUtc()
        val pedido = dbQuery {
            val row = PedidosTable.selectAll().where { PedidosTable.id eq pedidoId }.singleOrNull()
                ?: throw ApiException(HttpStatusCode.NotFound, "Pedido no encontrado", "ORDER_NOT_FOUND")
            val actual = row[PedidosTable.estado]
            validarTransicion(actual, nuevoEstado)

            if (nuevoEstado == EstadoPedido.LISTO) {
                val limite = ahora.toInstantUtc().plus(config.limiteRecogidaMinutos, DateTimeUnit.MINUTE, TimeZone.UTC).toLocalDateTimeUtc()
                PedidosTable.update({ PedidosTable.id eq pedidoId }) {
                    it[estado] = nuevoEstado
                    it[limiteRecogida] = limite
                }
            } else if (nuevoEstado == EstadoPedido.ENTREGADO) {
                PedidosTable.update({ PedidosTable.id eq pedidoId }) {
                    it[estado] = nuevoEstado
                    it[entregadoEn] = ahora
                }
            } else if (nuevoEstado == EstadoPedido.CANCELADO) {
                devolverStock(pedidoId)
                PedidosTable.update({ PedidosTable.id eq pedidoId }) {
                    it[estado] = nuevoEstado
                }
            } else {
                PedidosTable.update({ PedidosTable.id eq pedidoId }) {
                    it[estado] = nuevoEstado
                }
            }

            val nombre = UsuariosTable.selectAll().where { UsuariosTable.id eq row[PedidosTable.usuarioId] }
                .singleOrNull()?.get(UsuariosTable.nombre)
            obtenerPedidoRow(pedidoId, nombre, empleadoId, true)
        }

        when (nuevoEstado) {
            EstadoPedido.LISTO -> notificaciones.pedidoListo(pedido)
            EstadoPedido.NO_RECOGIDO -> {
                val estadoReputacion = reputacionService.registrarIncumplimiento(pedido.usuarioId, pedido.id, ahora)
                notificaciones.pedidoNoRecogido(pedido, estadoReputacion)
            }
            else -> Unit
        }
        return pedido
    }

    suspend fun validarQr(codigoQr: String, empleadoId: Int = 0): PedidoDto {
        val ahora = ahoraUtc()
        val qr = codigoQr.trim()
        if (qr.isBlank()) throw ApiException(HttpStatusCode.BadRequest, "codigoQr es requerido", "VALIDATION_ERROR")
        return dbQuery {
            val row = PedidosTable.selectAll().where { PedidosTable.codigoQr eq qr }.singleOrNull()
                ?: throw ApiException(HttpStatusCode.NotFound, "No se encontró un pedido con ese QR", "QR_NOT_FOUND")
            val actual = row[PedidosTable.estado]
            if (actual == EstadoPedido.ENTREGADO) {
                throw ApiException(HttpStatusCode.Conflict, "El pedido ya fue entregado", "ALREADY_DELIVERED")
            }
            if (actual == EstadoPedido.CANCELADO || actual == EstadoPedido.NO_RECOGIDO) {
                throw ApiException(HttpStatusCode.Conflict, "El pedido no está activo (estado: $actual)", "INVALID_STATE")
            }
            if (actual != EstadoPedido.LISTO && actual != EstadoPedido.EN_PREPARACION) {
                throw ApiException(HttpStatusCode.Conflict, "El pedido debe estar EN_PREPARACION o LISTO para entregarse", "INVALID_STATE")
            }
            PedidosTable.update({ PedidosTable.id eq row[PedidosTable.id] }) {
                it[estado] = EstadoPedido.ENTREGADO
                it[entregadoEn] = ahora
            }
            val nombre = UsuariosTable.selectAll().where { UsuariosTable.id eq row[PedidosTable.usuarioId] }
                .singleOrNull()?.get(UsuariosTable.nombre)
            obtenerPedidoRow(row[PedidosTable.id], nombre, empleadoId, true)
        }
    }

    // ---- Jobs support ----

    suspend fun cancelarPendientesExpirados(): Int {
        val ahora = ahoraUtc()
        val limite = ahora.toInstantUtc().minus(config.confirmacionMinutos, DateTimeUnit.MINUTE, TimeZone.UTC).toLocalDateTimeUtc()
        val expirados = dbQuery {
            PedidosTable.selectAll()
                .where { (PedidosTable.estado eq EstadoPedido.PENDIENTE_CONFIRMACION) and (PedidosTable.creadoEn lessEq limite) }
                .map { it[PedidosTable.id] to it[PedidosTable.usuarioId] }
        }

        var count = 0
        for ((pedidoId, usuarioId) in expirados) {
            val cancelado = dbQuery {
                val row = PedidosTable.selectAll().where { PedidosTable.id eq pedidoId }.singleOrNull()
                if (row != null && row[PedidosTable.estado] == EstadoPedido.PENDIENTE_CONFIRMACION) {
                    devolverStock(pedidoId)
                    PedidosTable.update({ PedidosTable.id eq pedidoId }) {
                        it[estado] = EstadoPedido.CANCELADO
                    }
                    val nombre = UsuariosTable.selectAll().where { UsuariosTable.id eq usuarioId }
                        .singleOrNull()?.get(UsuariosTable.nombre)
                    obtenerPedidoRow(pedidoId, nombre, 0, false)
                } else {
                    null
                }
            } ?: continue

            val estadoReputacion = reputacionService.registrarIncumplimiento(usuarioId, pedidoId, ahora)
            notificaciones.canceladoSinConfirmar(cancelado, estadoReputacion)
            count++
        }
        return count
    }

    /** Aviso al estudiante cuando faltan (como máximo) 5 minutos para el límite de recogida. */
    suspend fun enviarRecordatoriosRecogida(): Int {
        val ahora = ahoraUtc()
        val minutosAviso = config.limiteRecogidaMinutos.coerceAtMost(5).coerceAtLeast(1)
        val umbral = ahora.toInstantUtc()
            .plus(minutosAviso, DateTimeUnit.MINUTE, TimeZone.UTC)
            .toLocalDateTimeUtc()

        val candidatos = dbQuery {
            PedidosTable.selectAll()
                .where {
                    (PedidosTable.estado eq EstadoPedido.LISTO) and
                        (PedidosTable.limiteRecogida.isNotNull()) and
                        (PedidosTable.limiteRecogida greater ahora) and
                        (PedidosTable.limiteRecogida lessEq umbral)
                }
                .map { it[PedidosTable.id] to it[PedidosTable.usuarioId] }
        }

        candidatos.forEach { (pedidoId, usuarioId) ->
            val pedido = dbQuery {
                val row = PedidosTable.selectAll().where { PedidosTable.id eq pedidoId }.singleOrNull()
                if (row != null && row[PedidosTable.estado] == EstadoPedido.LISTO) {
                    val nombre = UsuariosTable.selectAll().where { UsuariosTable.id eq usuarioId }
                        .singleOrNull()?.get(UsuariosTable.nombre)
                    obtenerPedidoRow(pedidoId, nombre, 0, false)
                } else {
                    null
                }
            }
            pedido?.let { notificaciones.recordatorioRecogida(it) }
        }
        return candidatos.size
    }

    suspend fun marcarNoRecogidosExpirados(): Int {
        val ahora = ahoraUtc()
        val candidatos = dbQuery {
            PedidosTable.selectAll()
                .where {
                    (PedidosTable.estado eq EstadoPedido.LISTO) and
                        (PedidosTable.limiteRecogida.isNotNull()) and
                        (PedidosTable.limiteRecogida lessEq ahora)
                }
                .map { it[PedidosTable.id] to it[PedidosTable.usuarioId] }
        }
        var count = 0
        for ((pedidoId, usuarioId) in candidatos) {
            val pedido = dbQuery {
                val row = PedidosTable.selectAll().where { PedidosTable.id eq pedidoId }.singleOrNull()
                if (row != null && row[PedidosTable.estado] == EstadoPedido.LISTO) {
                    PedidosTable.update({ PedidosTable.id eq pedidoId }) {
                        it[estado] = EstadoPedido.NO_RECOGIDO
                    }
                    val nombre = UsuariosTable.selectAll().where { UsuariosTable.id eq usuarioId }
                        .singleOrNull()?.get(UsuariosTable.nombre)
                    obtenerPedidoRow(pedidoId, nombre, 0, false)
                } else {
                    null
                }
            }
            if (pedido != null) {
                val estadoReputacion = reputacionService.registrarIncumplimiento(usuarioId, pedidoId, ahora)
                notificaciones.pedidoNoRecogido(pedido, estadoReputacion)
                count++
            }
        }
        return count
    }

    // ---- Helpers ----

    private fun validarTransicion(actual: EstadoPedido, nuevo: EstadoPedido) {
        val permitidas: Set<EstadoPedido> = when (actual) {
            EstadoPedido.PENDIENTE_CONFIRMACION -> setOf(EstadoPedido.EN_PREPARACION, EstadoPedido.CANCELADO)
            EstadoPedido.EN_PREPARACION -> setOf(EstadoPedido.LISTO, EstadoPedido.CANCELADO)
            EstadoPedido.LISTO -> setOf(EstadoPedido.ENTREGADO, EstadoPedido.NO_RECOGIDO)
            EstadoPedido.ENTREGADO -> emptySet()
            EstadoPedido.NO_RECOGIDO -> emptySet()
            EstadoPedido.CANCELADO -> emptySet()
        }
        if (nuevo !in permitidas) {
            throw ApiException(HttpStatusCode.Conflict, "Transición inválida: $actual -> $nuevo", "INVALID_TRANSITION")
        }
    }

    private fun devolverStock(pedidoId: Int) {
        val items = PedidoProductosTable.selectAll().where { PedidoProductosTable.pedidoId eq pedidoId }
        items.forEach { item ->
            val productoId = item[PedidoProductosTable.productoId]
            val cantidad = item[PedidoProductosTable.cantidad]
            ProductosTable.update({ ProductosTable.id eq productoId }) {
                with(SqlExpressionBuilder) {
                    it.update(stock, stock + cantidad)
                }
            }
        }
    }

    private fun obtenerPedidoRow(
        pedidoId: Int,
        nombreUsuario: String?,
        viewerId: Int,
        viewerEsEmpleado: Boolean,
    ): PedidoDto {
        val row = PedidosTable.selectAll().where { PedidosTable.id eq pedidoId }.single()
        return mapPedido(row, nombreUsuario, viewerId, viewerEsEmpleado)
    }

    private fun mapPedido(
        row: ResultRow,
        nombreUsuario: String?,
        viewerId: Int,
        viewerEsEmpleado: Boolean,
    ): PedidoDto {
        val pedidoId = row[PedidosTable.id]
        val promociones = (PedidoPromocionesTable innerJoin PromocionesTable)
            .select(
                PedidoPromocionesTable.promocionId,
                PromocionesTable.titulo,
                PedidoPromocionesTable.cantidad,
                PedidoPromocionesTable.precio,
            )
            .where { PedidoPromocionesTable.pedidoId eq pedidoId }
            .orderBy(PedidoPromocionesTable.promocionId)
            .map { promoRow ->
                val promoId = promoRow[PedidoPromocionesTable.promocionId]
                val promoCantidad = promoRow[PedidoPromocionesTable.cantidad]
                val componentes = (PromocionProductosTable innerJoin ProductosTable)
                    .select(
                        PromocionProductosTable.productoId,
                        ProductosTable.nombre,
                        PromocionProductosTable.cantidad,
                        ProductosTable.precio,
                        ProductosTable.tiempoPreparacion,
                    )
                    .where { PromocionProductosTable.promocionId eq promoId }
                    .orderBy(PromocionProductosTable.productoId)
                    .map { comp ->
                        PedidoProductoDto(
                            productoId = comp[PromocionProductosTable.productoId],
                            nombreProducto = comp[ProductosTable.nombre],
                            cantidad = comp[PromocionProductosTable.cantidad] * promoCantidad,
                            precioUnitario = comp[ProductosTable.precio].toDouble(),
                            tiempoPreparacion = comp[ProductosTable.tiempoPreparacion],
                        )
                    }
                PedidoPromocionDto(
                    promocionId = promoId,
                    nombrePromocion = promoRow[PromocionesTable.titulo],
                    cantidad = promoCantidad,
                    precioUnitario = promoRow[PedidoPromocionesTable.precio].toDouble(),
                    componentes = componentes,
                )
            }

        // Los componentes de combos ya se muestran dentro de `promociones`; se restan
        // de `items` para no duplicarlos en la UI. Los pedidos antiguos no tienen combos.
        val consumidoPorCombos = mutableMapOf<Int, Int>()
        promociones.forEach { promo ->
            promo.componentes.forEach { comp ->
                consumidoPorCombos[comp.productoId] = (consumidoPorCombos[comp.productoId] ?: 0) + comp.cantidad
            }
        }
        val items = (PedidoProductosTable innerJoin ProductosTable)
            .select(
                PedidoProductosTable.productoId,
                ProductosTable.nombre,
                PedidoProductosTable.cantidad,
                PedidoProductosTable.precio,
                ProductosTable.tiempoPreparacion,
            )
            .where { PedidoProductosTable.pedidoId eq pedidoId }
            .mapNotNull {
                val productoId = it[PedidoProductosTable.productoId]
                val cantidad = it[PedidoProductosTable.cantidad] - (consumidoPorCombos[productoId] ?: 0)
                if (cantidad <= 0) return@mapNotNull null
                PedidoProductoDto(
                    productoId = productoId,
                    nombreProducto = it[ProductosTable.nombre],
                    cantidad = cantidad,
                    precioUnitario = it[PedidoProductosTable.precio].toDouble(),
                    tiempoPreparacion = it[ProductosTable.tiempoPreparacion],
                )
            }
        val llegada = LlegadasTable.selectAll()
            .where { LlegadasTable.pedidoId eq pedidoId }
            .singleOrNull()
            ?.let {
                LlegadaDto(
                    latitud = it[LlegadasTable.latitud],
                    longitud = it[LlegadasTable.longitud],
                    distanciaMetros = it[LlegadasTable.distancia],
                    fecha = it[LlegadasTable.fecha].toUtcIsoString(),
                )
            }
        val creado = row[PedidosTable.creadoEn]
        val confirmacionExpira = creado.toInstantUtc()
            .plus(config.confirmacionMinutos, DateTimeUnit.MINUTE, TimeZone.UTC)
        return PedidoDto(
            id = pedidoId,
            usuarioId = row[PedidosTable.usuarioId],
            nombreUsuario = nombreUsuario,
            estado = row[PedidosTable.estado],
            total = row[PedidosTable.total].toDouble(),
            horaRecogida = row[PedidosTable.horaRecogida]?.toUtcIsoString(),
            codigoQr = row[PedidosTable.codigoQr],
            creadoEn = creado.toUtcIsoString(),
            confirmadoEn = row[PedidosTable.confirmadoEn]?.toUtcIsoString(),
            confirmacionExpiraEn = confirmacionExpira.toString(),
            limiteRecogida = row[PedidosTable.limiteRecogida]?.toUtcIsoString(),
            entregadoEn = row[PedidosTable.entregadoEn]?.toUtcIsoString(),
            items = items,
            promociones = promociones,
            llegada = llegada,
            mensajesNoLeidos = ChatUnread.contarEnTx(pedidoId, viewerId, viewerEsEmpleado),
        )
    }
}
