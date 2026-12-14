package comedorapp.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import comedorapp.data.local.entity.CategoriaEntity
import comedorapp.data.local.entity.ProductoEntity
import comedorapp.data.local.entity.PromocionComponenteEntity
import comedorapp.data.local.entity.PromocionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ProductoDao {
    @Query("SELECT * FROM categorias ORDER BY nombre")
    fun observarCategorias(): Flow<List<CategoriaEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarCategorias(items: List<CategoriaEntity>)

    @Query("DELETE FROM categorias")
    suspend fun limpiarCategorias()

    @Query("SELECT * FROM productos ORDER BY nombre")
    fun observarProductos(): Flow<List<ProductoEntity>>

    @Query("SELECT * FROM productos WHERE categoriaId = :categoriaId ORDER BY nombre")
    fun observarProductosPorCategoria(categoriaId: Int): Flow<List<ProductoEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarProductos(items: List<ProductoEntity>)

    @Query("DELETE FROM productos")
    suspend fun limpiarProductos()

    @Query("SELECT * FROM promociones ORDER BY id DESC")
    fun observarPromociones(): Flow<List<PromocionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarPromociones(items: List<PromocionEntity>)

    @Query("DELETE FROM promociones")
    suspend fun limpiarPromociones()

    @Query("SELECT * FROM promocion_componentes")
    fun observarComponentesPromociones(): Flow<List<PromocionComponenteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarComponentesPromociones(items: List<PromocionComponenteEntity>)

    @Query("DELETE FROM promocion_componentes")
    suspend fun limpiarComponentesPromociones()
}
