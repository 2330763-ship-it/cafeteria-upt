package comedorapp.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import comedorapp.data.local.entity.PedidoEntity
import comedorapp.data.local.entity.PedidoProductoEntity
import comedorapp.data.local.entity.PedidoPromocionComponenteEntity
import comedorapp.data.local.entity.PedidoPromocionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PedidoDao {
    @Query("SELECT * FROM pedidos ORDER BY creadoEn DESC")
    fun observarPedidos(): Flow<List<PedidoEntity>>

    @Query("SELECT * FROM pedido_productos WHERE pedidoId = :pedidoId")
    fun observarItems(pedidoId: Int): Flow<List<PedidoProductoEntity>>

    @Query("SELECT * FROM pedido_productos")
    suspend fun obtenerTodosLosItems(): List<PedidoProductoEntity>

    @Query("SELECT * FROM pedido_productos")
    fun observarTodosLosItems(): Flow<List<PedidoProductoEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarPedidos(items: List<PedidoEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarItems(items: List<PedidoProductoEntity>)

    @Query("SELECT * FROM pedido_promociones")
    fun observarTodasLasPromociones(): Flow<List<PedidoPromocionEntity>>

    @Query("SELECT * FROM pedido_promocion_componentes")
    fun observarTodosLosComponentesPromociones(): Flow<List<PedidoPromocionComponenteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarPromocionesPedido(items: List<PedidoPromocionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarComponentesPromocionesPedido(items: List<PedidoPromocionComponenteEntity>)

    @Query("DELETE FROM pedido_productos WHERE pedidoId = :pedidoId")
    suspend fun limpiarItemsDePedido(pedidoId: Int)

    @Transaction
    suspend fun reemplazarPedidos(
        pedidos: List<PedidoEntity>,
        items: List<PedidoProductoEntity>,
        promociones: List<PedidoPromocionEntity> = emptyList(),
        componentesPromociones: List<PedidoPromocionComponenteEntity> = emptyList(),
    ) {
        limpiarPedidos()
        limpiarItems()
        limpiarPromocionesPedido()
        limpiarComponentesPromocionesPedido()
        guardarPedidos(pedidos)
        guardarItems(items)
        guardarPromocionesPedido(promociones)
        guardarComponentesPromocionesPedido(componentesPromociones)
    }

    @Query("DELETE FROM pedidos")
    suspend fun limpiarPedidos()

    @Query("DELETE FROM pedido_productos")
    suspend fun limpiarItems()

    @Query("DELETE FROM pedido_promociones")
    suspend fun limpiarPromocionesPedido()

    @Query("DELETE FROM pedido_promocion_componentes")
    suspend fun limpiarComponentesPromocionesPedido()
}
