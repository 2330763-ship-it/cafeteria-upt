package comedorapp.server.services

import comedorapp.server.auth.ApiException
import comedorapp.server.db.DatabaseFactory.dbQuery
import comedorapp.server.db.tables.CategoriasTable
import comedorapp.server.db.tables.ProductosTable
import comedorapp.server.db.tables.PromocionesTable
import comedorapp.server.db.tables.ResenasTable
import comedorapp.shared.*
import io.ktor.http.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import java.math.BigDecimal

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
        vigenteHasta = this[PromocionesTable.vigenteHasta]?.toString(),
        activa = this[PromocionesTable.activa],
    )
}

fun parseDateTime(value: String): kotlinx.datetime.LocalDateTime {
    return runCatching { kotlinx.datetime.LocalDateTime.parse(value) }
        .getOrElse { throw ApiException(HttpStatusCode.BadRequest, "Fecha inválida: $value (usa ISO-8601, ej. 2026-05-13T14:30:00)", "INVALID_DATE") }
}
