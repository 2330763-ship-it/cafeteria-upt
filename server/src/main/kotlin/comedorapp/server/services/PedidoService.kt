package comedorapp.server.services

import comedorapp.server.auth.ApiException
import comedorapp.server.config.AppConfig
import comedorapp.server.db.DatabaseFactory.dbQuery
import comedorapp.server.db.tables.*
import comedorapp.shared.*
import io.ktor.http.*
import kotlinx.datetime.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import java.math.BigDecimal
import java.util.UUID

class PedidoService(
    private val config: AppConfig,
    private val reputacionService: ReputacionService,
) {

    suspend fun crearPedido(usuarioId: Int, req: CrearPedidoRequest): PedidoDto {
        if (req.items.isEmpty()) throw ApiException(HttpStatusCode.BadRequest, "El pedido debe tener al menos un producto", "EMPTY_ORDER")

        val ahora = ahoraUtc()
        // Verifica reputación/restricción (también aplica recuperación).
        reputacionService.asegurarPuedePedir(usuarioId, ahora)

        val horaRecogida = req.horaRecogida?.let { parseDateTime(it) }

        return dbQuery {
            val usuario = UsuariosTable.selectAll().where { UsuariosTable.id eq usuarioId }.singleOrNull()
                ?: throw ApiException(HttpStatusCode.NotFound, "Usuario no encontrado", "USER_NOT_FOUND")

            // Consolidar items por productoId
            val cantidades = req.items.groupBy { it.productoId }
                .mapValues { (_, list) -> list.sumOf { it.cantidad } }

            if (cantidades.any { it.value <= 0 }) {
                throw ApiException(HttpStatusCode.BadRequest, "La cantidad debe ser mayor a 0", "INVALID_QUANTITY")
            }

            val productoRows = ProductosTable.selectAll()
                .where { ProductosTable.id inList cantidades.keys.toList() }
                .associateBy { it[ProductosTable.id] }

            if (productoRows.size != cantidades.size) {
                throw ApiException(HttpStatusCode.BadRequest, "Uno o más productos no existen", "PRODUCT_NOT_FOUND")
            }

            var total = BigDecimal.ZERO
            cantidades.forEach { (productoId, cantidad) ->
                val p = productoRows[productoId]!!
                if (!p[ProductosTable.disponible]) {
                    throw ApiException(HttpStatusCode.BadRequest, "El producto '${p[ProductosTable.nombre]}' no está disponible", "PRODUCT_UNAVAILABLE")
                }
                if (p[ProductosTable.stock] < cantidad) {
                    throw ApiException(HttpStatusCode.BadRequest, "Stock insuficiente para '${p[ProductosTable.nombre]}'", "INSUFFICIENT_STOCK")
                }
                total = total + p[ProductosTable.precio].multiply(BigDecimal.valueOf(cantidad.toLong()))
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

            cantidades.forEach { (productoId, cantidad) ->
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

            obtenerPedidoRow(pedidoId, usuario[UsuariosTable.nombre])
        }
    }

    suspend fun listarMisPedidos(usuarioId: Int): List<PedidoDto> = dbQuery {
        val usuario = UsuariosTable.selectAll().where { UsuariosTable.id eq usuarioId }.singleOrNull()
        val nombre = usuario?.get(UsuariosTable.nombre)
        PedidosTable.selectAll()
            .where { PedidosTable.usuarioId eq usuarioId }
            .orderBy(PedidosTable.creadoEn, SortOrder.DESC)
            .map { mapPedido(it, nombre) }
    }

    suspend fun obtenerPedido(usuarioId: Int, rol: Rol, pedidoId: Int): PedidoDto = dbQuery {
        val row = PedidosTable.selectAll().where { PedidosTable.id eq pedidoId }.singleOrNull()
            ?: throw ApiException(HttpStatusCode.NotFound, "Pedido no encontrado", "ORDER_NOT_FOUND")
        if (rol != Rol.EMPLEADO && row[PedidosTable.usuarioId] != usuarioId) {
            throw ApiException(HttpStatusCode.Forbidden, "No puedes ver este pedido", "FORBIDDEN")
        }
        val nombre = UsuariosTable.selectAll().where { UsuariosTable.id eq row[PedidosTable.usuarioId] }
            .singleOrNull()?.get(UsuariosTable.nombre)
        mapPedido(row, nombre)
    }

    suspend fun confirmarPedido(usuarioId: Int, pedidoId: Int): PedidoDto {
        val ahora = ahoraUtc()
        return dbQuery {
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
                // Expiró la ventana de confirmación: se cancela.
                PedidosTable.update({ PedidosTable.id eq pedidoId }) {
                    it[estado] = EstadoPedido.CANCELADO
                }
                throw ApiException(HttpStatusCode.Conflict, "El tiempo de confirmación expiró (5 minutos). El pedido fue cancelado.", "CONFIRMATION_EXPIRED")
            }

            PedidosTable.update({ PedidosTable.id eq pedidoId }) {
                it[estado] = EstadoPedido.EN_PREPARACION
                it[confirmadoEn] = ahora
            }
            val nombre = UsuariosTable.selectAll().where { UsuariosTable.id eq usuarioId }.singleOrNull()?.get(UsuariosTable.nombre)
            obtenerPedidoRow(pedidoId, nombre)
        }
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
        obtenerPedidoRow(pedidoId, nombre)
    }

    suspend fun marcarLlegue(usuarioId: Int, pedidoId: Int): PedidoDto = dbQuery {
        val row = PedidosTable.selectAll().where { PedidosTable.id eq pedidoId }.singleOrNull()
            ?: throw ApiException(HttpStatusCode.NotFound, "Pedido no encontrado", "ORDER_NOT_FOUND")
        if (row[PedidosTable.usuarioId] != usuarioId) {
            throw ApiException(HttpStatusCode.Forbidden, "No puedes modificar este pedido", "FORBIDDEN")
        }
        if (row[PedidosTable.estado] != EstadoPedido.LISTO) {
            throw ApiException(HttpStatusCode.Conflict, "Solo puedes marcar 'Ya llegué' cuando el pedido esté LISTO", "INVALID_STATE")
        }
        // La validación GPS real se implementa en fase 6. Aquí solo registramos la intención.
        val nombre = UsuariosTable.selectAll().where { UsuariosTable.id eq usuarioId }.singleOrNull()?.get(UsuariosTable.nombre)
        obtenerPedidoRow(pedidoId, nombre)
    }

    // ---- Empleado ----

    suspend fun listarPedidosPorEstado(estado: EstadoPedido?): List<PedidoDto> = dbQuery {
        val query = if (estado != null) {
            PedidosTable.selectAll().where { PedidosTable.estado eq estado }
        } else {
            PedidosTable.selectAll()
        }
        val usuarios = UsuariosTable.selectAll().associate { it[UsuariosTable.id] to it[UsuariosTable.nombre] }
        query.orderBy(PedidosTable.creadoEn, SortOrder.DESC).map { mapPedido(it, usuarios[it[PedidosTable.usuarioId]]) }
    }

    suspend fun cambiarEstado(empleadoId: Int, pedidoId: Int, nuevoEstado: EstadoPedido): PedidoDto {
        val ahora = ahoraUtc()
        return dbQuery {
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
            obtenerPedidoRow(pedidoId, nombre)
        }
    }

    suspend fun validarQr(codigoQr: String): PedidoDto {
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
            obtenerPedidoRow(row[PedidosTable.id], nombre)
        }
    }

    // ---- Jobs support ----

    suspend fun cancelarPendientesExpirados(): Int {
        val ahora = ahoraUtc()
        val limite = ahora.toInstantUtc().minus(config.confirmacionMinutos, DateTimeUnit.MINUTE, TimeZone.UTC).toLocalDateTimeUtc()
        return dbQuery {
            val expirados = PedidosTable.selectAll()
                .where { (PedidosTable.estado eq EstadoPedido.PENDIENTE_CONFIRMACION) and (PedidosTable.creadoEn lessEq limite) }
                .map { it[PedidosTable.id] }
            expirados.forEach { pedidoId ->
                devolverStock(pedidoId)
                PedidosTable.update({ PedidosTable.id eq pedidoId }) {
                    it[estado] = EstadoPedido.CANCELADO
                }
            }
            expirados.size
        }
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
            val marcado = dbQuery {
                val row = PedidosTable.selectAll().where { PedidosTable.id eq pedidoId }.singleOrNull()
                if (row != null && row[PedidosTable.estado] == EstadoPedido.LISTO) {
                    PedidosTable.update({ PedidosTable.id eq pedidoId }) {
                        it[estado] = EstadoPedido.NO_RECOGIDO
                    }
                    true
                } else false
            }
            if (marcado) {
                reputacionService.registrarIncumplimiento(usuarioId, pedidoId, ahora)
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

    private fun obtenerPedidoRow(pedidoId: Int, nombreUsuario: String?): PedidoDto {
        val row = PedidosTable.selectAll().where { PedidosTable.id eq pedidoId }.single()
        return mapPedido(row, nombreUsuario)
    }

    private fun mapPedido(row: ResultRow, nombreUsuario: String?): PedidoDto {
        val pedidoId = row[PedidosTable.id]
                val items = (PedidoProductosTable innerJoin ProductosTable)
            .select(
                PedidoProductosTable.productoId,
                ProductosTable.nombre,
                PedidoProductosTable.cantidad,
                PedidoProductosTable.precio,
                ProductosTable.tiempoPreparacion,
            )
            .where { PedidoProductosTable.pedidoId eq pedidoId }
            .map {
                PedidoProductoDto(
                    productoId = it[PedidoProductosTable.productoId],
                    nombreProducto = it[ProductosTable.nombre],
                    cantidad = it[PedidoProductosTable.cantidad],
                    precioUnitario = it[PedidoProductosTable.precio].toDouble(),
                    tiempoPreparacion = it[ProductosTable.tiempoPreparacion],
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
        )
    }
}
