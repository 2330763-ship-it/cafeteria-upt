package comedorapp.server.services

import comedorapp.server.auth.ApiException
import comedorapp.server.db.DatabaseFactory.dbQuery
import comedorapp.server.db.tables.CategoriasTable
import comedorapp.server.db.tables.PedidoProductosTable
import comedorapp.server.db.tables.PedidosTable
import comedorapp.server.db.tables.ProductosTable
import comedorapp.server.db.tables.PromocionesTable
import comedorapp.server.db.tables.ResenasTable
import comedorapp.server.db.tables.UsuariosTable
import comedorapp.shared.*
import io.ktor.http.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import java.math.BigDecimal
import kotlin.math.roundToInt

class MenuService {

    suspend fun listarCategorias(): List<CategoriaDto> = dbQuery {
        CategoriasTable.selectAll().orderBy(CategoriasTable.nombre).map {
            CategoriaDto(id = it[CategoriasTable.id], nombre = it[CategoriasTable.nombre])
        }
    }

    suspend fun crearCategoria(nombre: String): CategoriaDto {
        val n = nombre.trim()
        if (n.isBlank()) throw ApiException(HttpStatusCode.BadRequest, "El nombre es requerido", "VALIDATION_ERROR")
        return dbQuery {
            val id = CategoriasTable.insert { it[CategoriasTable.nombre] = n } get CategoriasTable.id
            CategoriaDto(id = id, nombre = n)
        }
    }

    suspend fun listarProductos(categoriaId: Int?): List<ProductoDto> = dbQuery {
        val query = if (categoriaId != null) {
            ProductosTable.selectAll().where { ProductosTable.categoriaId eq categoriaId }
        } else {
            ProductosTable.selectAll()
        }

        val avgCol = ResenasTable.calificacion.avg()
        val promedios = ResenasTable
            .select(ResenasTable.productoId, avgCol)
            .groupBy(ResenasTable.productoId)
            .associate { row ->
                val avg = row[avgCol]?.toDouble()
                row[ResenasTable.productoId] to avg
            }

        query.orderBy(ProductosTable.nombre).map { row ->
            val id = row[ProductosTable.id]
            row.toProductoDto(promedios[id])
        }
    }

    suspend fun obtenerProducto(id: Int): ProductoDto = dbQuery {
        val row = ProductosTable.selectAll().where { ProductosTable.id eq id }.singleOrNull()
            ?: throw ApiException(HttpStatusCode.NotFound, "Producto no encontrado", "PRODUCT_NOT_FOUND")
        val avgCol = ResenasTable.calificacion.avg()
        val avg = ResenasTable.select(avgCol)
            .where { ResenasTable.productoId eq id }
            .singleOrNull()
            ?.get(avgCol)?.toDouble()
        row.toProductoDto(avg)
    }

    suspend fun crearProducto(req: ProductoRequest): ProductoDto = dbQuery {
        validarProducto(req)
        asegurarCategoriaExiste(req.categoriaId)
        val id = ProductosTable.insert {
            it[categoriaId] = req.categoriaId
            it[nombre] = req.nombre.trim()
            it[descripcion] = req.descripcion.trim()
            it[precio] = BigDecimal.valueOf(req.precio)
            it[disponible] = req.disponible
            it[empaquetado] = req.empaquetado
            it[imagenUrl] = req.imagenUrl?.trim()?.ifBlank { null }
            it[stock] = req.stock
            it[tiempoPreparacion] = req.tiempoPreparacion
        } get ProductosTable.id
        ProductosTable.selectAll().where { ProductosTable.id eq id }.single().toProductoDto(null)
    }

    suspend fun actualizarProducto(id: Int, req: ProductoRequest): ProductoDto = dbQuery {
        validarProducto(req)
        asegurarCategoriaExiste(req.categoriaId)
        val updated = ProductosTable.update({ ProductosTable.id eq id }) {
            it[categoriaId] = req.categoriaId
            it[nombre] = req.nombre.trim()
            it[descripcion] = req.descripcion.trim()
            it[precio] = BigDecimal.valueOf(req.precio)
            it[disponible] = req.disponible
            it[empaquetado] = req.empaquetado
            it[imagenUrl] = req.imagenUrl?.trim()?.ifBlank { null }
            it[stock] = req.stock
            it[tiempoPreparacion] = req.tiempoPreparacion
        }
        if (updated == 0) throw ApiException(HttpStatusCode.NotFound, "Producto no encontrado", "PRODUCT_NOT_FOUND")
        ProductosTable.selectAll().where { ProductosTable.id eq id }.single().toProductoDto(null)
    }

    suspend fun eliminarProducto(id: Int): MensajeResponse = dbQuery {
        val enPedidos = PedidoProductosTable.selectAll()
            .where { PedidoProductosTable.productoId eq id }
            .count() > 0
        if (enPedidos) {
            throw ApiException(
                HttpStatusCode.Conflict,
                "Este producto ya aparece en pedidos. Márcalo como no disponible en lugar de eliminarlo.",
                "PRODUCT_IN_USE",
            )
        }
        val deleted = ProductosTable.deleteWhere { ProductosTable.id eq id }
        if (deleted == 0) throw ApiException(HttpStatusCode.NotFound, "Producto no encontrado", "PRODUCT_NOT_FOUND")
        MensajeResponse("Producto eliminado")
    }

    suspend fun actualizarDisponibilidad(id: Int, disponible: Boolean): ProductoDto = dbQuery {
        val updated = ProductosTable.update({ ProductosTable.id eq id }) { it[ProductosTable.disponible] = disponible }
        if (updated == 0) throw ApiException(HttpStatusCode.NotFound, "Producto no encontrado", "PRODUCT_NOT_FOUND")
        ProductosTable.selectAll().where { ProductosTable.id eq id }.single().toProductoDto(null)
    }

    suspend fun actualizarStock(id: Int, stock: Int): ProductoDto = dbQuery {
        if (stock < 0) throw ApiException(HttpStatusCode.BadRequest, "El stock no puede ser negativo", "VALIDATION_ERROR")
        val updated = ProductosTable.update({ ProductosTable.id eq id }) { it[ProductosTable.stock] = stock }
        if (updated == 0) throw ApiException(HttpStatusCode.NotFound, "Producto no encontrado", "PRODUCT_NOT_FOUND")
        ProductosTable.selectAll().where { ProductosTable.id eq id }.single().toProductoDto(null)
    }

    suspend fun listarPromociones(): List<PromocionDto> = dbQuery {
        PromocionesTable.selectAll().orderBy(PromocionesTable.id, SortOrder.DESC).map { it.toPromocionDto() }
    }

    suspend fun crearPromocion(req: PromocionRequest): PromocionDto = dbQuery {
        validarPromocion(req)
        val id = PromocionesTable.insert {
            it[titulo] = req.titulo.trim()
            it[descripcion] = req.descripcion.trim()
            it[precioCombo] = BigDecimal.valueOf(req.precioCombo)
            it[vigenteHasta] = req.vigenteHasta?.let { parseDateTime(it) }
            it[activa] = req.activa
        } get PromocionesTable.id
        PromocionesTable.selectAll().where { PromocionesTable.id eq id }.single().toPromocionDto()
    }

    suspend fun actualizarPromocion(id: Int, req: PromocionRequest): PromocionDto = dbQuery {
        validarPromocion(req)
        val updated = PromocionesTable.update({ PromocionesTable.id eq id }) {
            it[titulo] = req.titulo.trim()
            it[descripcion] = req.descripcion.trim()
            it[precioCombo] = BigDecimal.valueOf(req.precioCombo)
            it[vigenteHasta] = req.vigenteHasta?.let { parseDateTime(it) }
            it[activa] = req.activa
        }
        if (updated == 0) throw ApiException(HttpStatusCode.NotFound, "Promoción no encontrada", "PROMO_NOT_FOUND")
        PromocionesTable.selectAll().where { PromocionesTable.id eq id }.single().toPromocionDto()
    }

    suspend fun eliminarPromocion(id: Int): MensajeResponse = dbQuery {
        val deleted = PromocionesTable.deleteWhere { PromocionesTable.id eq id }
        if (deleted == 0) throw ApiException(HttpStatusCode.NotFound, "Promoción no encontrada", "PROMO_NOT_FOUND")
        MensajeResponse("Promoción eliminada")
    }

    // ===================== RESEÑAS =====================

    /** Reseñas de un producto con promedio/total calculados al vuelo. */
    suspend fun listarResenas(productoId: Int, usuarioId: Int): ResenasProductoDto = dbQuery {
        resumenResenasEnTx(productoId, usuarioId)
    }

    /**
     * Crea o actualiza la reseña del usuario para el producto.
     * Solo se permite si el usuario tiene un pedido ENTREGADO que incluya el producto.
     */
    suspend fun crearResena(usuarioId: Int, productoId: Int, req: CrearResenaRequest): ResenasProductoDto {
        if (req.calificacion !in 1..5) {
            throw ApiException(
                HttpStatusCode.BadRequest,
                "La calificación debe ser de 1 a 5 estrellas",
                "INVALID_RATING",
            )
        }
        val comentario = req.comentario.trim()
        if (comentario.length > 300) {
            throw ApiException(
                HttpStatusCode.BadRequest,
                "El comentario no puede superar los 300 caracteres",
                "COMMENT_TOO_LONG",
            )
        }
        return dbQuery {
            asegurarProductoExiste(productoId)
            if (!puedeResenarEnTx(usuarioId, productoId)) {
                throw ApiException(
                    HttpStatusCode.Forbidden,
                    "Solo puedes calificar productos de pedidos entregados",
                    "REVIEW_NOT_ALLOWED",
                )
            }

            val existente = ResenasTable.selectAll()
                .where {
                    (ResenasTable.productoId eq productoId) and (ResenasTable.usuarioId eq usuarioId)
                }
                .singleOrNull()

            val fecha = ahoraUtc()
            if (existente == null) {
                ResenasTable.insert {
                    it[ResenasTable.productoId] = productoId
                    it[ResenasTable.usuarioId] = usuarioId
                    it[calificacion] = req.calificacion
                    it[ResenasTable.comentario] = comentario
                    it[ResenasTable.fecha] = fecha
                }
            } else {
                ResenasTable.update({ ResenasTable.id eq existente[ResenasTable.id] }) {
                    it[calificacion] = req.calificacion
                    it[ResenasTable.comentario] = comentario
                    it[ResenasTable.fecha] = fecha
                }
            }

            resumenResenasEnTx(productoId, usuarioId)
        }
    }

    /** Debe llamarse dentro de una transacción Exposed. */
    private fun resumenResenasEnTx(productoId: Int, usuarioId: Int): ResenasProductoDto {
        asegurarProductoExiste(productoId)

        val avgCol = ResenasTable.calificacion.avg()
        val totalCol = ResenasTable.id.count()
        val agregado = ResenasTable
            .select(avgCol, totalCol)
            .where { ResenasTable.productoId eq productoId }
            .single()
        val promedio = agregado[avgCol]?.toDouble() ?: 0.0
        val total = agregado[totalCol].toInt()

        val filas = (ResenasTable innerJoin UsuariosTable)
            .selectAll()
            .where { ResenasTable.productoId eq productoId }
            .orderBy(ResenasTable.fecha, SortOrder.DESC)
            .toList()

        return ResenasProductoDto(
            productoId = productoId,
            promedio = (promedio * 10).roundToInt() / 10.0,
            total = total,
            resenas = filas.map { it.toResenaDto(abreviado = true) },
            puedeResenar = puedeResenarEnTx(usuarioId, productoId),
            miResena = filas.firstOrNull { it[ResenasTable.usuarioId] == usuarioId }
                ?.toResenaDto(abreviado = false),
        )
    }

    /** True si el usuario recibió (ENTREGADO) algún pedido que incluya el producto. */
    private fun puedeResenarEnTx(usuarioId: Int, productoId: Int): Boolean =
        (PedidosTable innerJoin PedidoProductosTable)
            .selectAll()
            .where {
                (PedidosTable.usuarioId eq usuarioId) and
                    (PedidosTable.estado eq EstadoPedido.ENTREGADO) and
                    (PedidoProductosTable.productoId eq productoId)
            }
            .count() > 0

    private fun asegurarProductoExiste(productoId: Int) {
        val existe = ProductosTable.selectAll().where { ProductosTable.id eq productoId }.count() > 0
        if (!existe) throw ApiException(HttpStatusCode.NotFound, "Producto no encontrado", "PRODUCT_NOT_FOUND")
    }

    private fun ResultRow.toResenaDto(abreviado: Boolean): ResenaDto {
        val nombre = this[UsuariosTable.nombre]
        return ResenaDto(
            id = this[ResenasTable.id],
            productoId = this[ResenasTable.productoId],
            usuarioId = this[ResenasTable.usuarioId],
            nombreUsuario = if (abreviado) abreviarNombre(nombre) else nombre,
            calificacion = this[ResenasTable.calificacion],
            comentario = this[ResenasTable.comentario],
            fecha = this[ResenasTable.fecha].toUtcIsoString(),
        )
    }

    /** "Ana García" -> "Ana G."; conserva el nombre y abrevia los apellidos. */
    private fun abreviarNombre(nombre: String): String {
        val partes = nombre.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (partes.size <= 1) return partes.firstOrNull().orEmpty()
        val iniciales = partes.drop(1).map { "${it.first().uppercaseChar()}." }
        return (listOf(partes.first()) + iniciales).joinToString(" ")
    }

    private fun validarProducto(req: ProductoRequest) {
        if (req.nombre.isBlank()) throw ApiException(HttpStatusCode.BadRequest, "El nombre es requerido", "VALIDATION_ERROR")
        if (req.precio < 0) throw ApiException(HttpStatusCode.BadRequest, "El precio no puede ser negativo", "VALIDATION_ERROR")
        if (req.stock < 0) throw ApiException(HttpStatusCode.BadRequest, "El stock no puede ser negativo", "VALIDATION_ERROR")
    }

    private fun validarPromocion(req: PromocionRequest) {
        if (req.titulo.isBlank()) throw ApiException(HttpStatusCode.BadRequest, "El título es requerido", "VALIDATION_ERROR")
        if (req.precioCombo < 0) throw ApiException(HttpStatusCode.BadRequest, "El precio no puede ser negativo", "VALIDATION_ERROR")
    }

    private fun asegurarCategoriaExiste(categoriaId: Int) {
        val exists = CategoriasTable.selectAll().where { CategoriasTable.id eq categoriaId }.count() > 0
        if (!exists) throw ApiException(HttpStatusCode.BadRequest, "Categoría no existe", "CATEGORY_NOT_FOUND")
    }

    private fun ResultRow.toProductoDto(promedio: Double?): ProductoDto = ProductoDto(
        id = this[ProductosTable.id],
        categoriaId = this[ProductosTable.categoriaId],
        nombre = this[ProductosTable.nombre],
        descripcion = this[ProductosTable.descripcion],
        precio = this[ProductosTable.precio].toDouble(),
        disponible = this[ProductosTable.disponible],
        empaquetado = this[ProductosTable.empaquetado],
        imagenUrl = this[ProductosTable.imagenUrl],
        stock = this[ProductosTable.stock],
        calificacionPromedio = promedio,
        tiempoPreparacion = this[ProductosTable.tiempoPreparacion],
    )

    private fun ResultRow.toPromocionDto(): PromocionDto = PromocionDto(
        id = this[PromocionesTable.id],
        titulo = this[PromocionesTable.titulo],
        descripcion = this[PromocionesTable.descripcion],
        precioCombo = this[PromocionesTable.precioCombo].toDouble(),
        vigenteHasta = this[PromocionesTable.vigenteHasta]?.toUtcIsoString(),
        activa = this[PromocionesTable.activa],
    )
}
