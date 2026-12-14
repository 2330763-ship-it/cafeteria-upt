package comedorapp.data.local.database

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import comedorapp.data.local.dao.PedidoDao
import comedorapp.data.local.dao.ProductoDao
import comedorapp.data.local.dao.UsuarioDao
import comedorapp.data.local.entity.CategoriaEntity
import comedorapp.data.local.entity.PedidoEntity
import comedorapp.data.local.entity.PedidoProductoEntity
import comedorapp.data.local.entity.PedidoPromocionComponenteEntity
import comedorapp.data.local.entity.PedidoPromocionEntity
import comedorapp.data.local.entity.ProductoEntity
import comedorapp.data.local.entity.PromocionComponenteEntity
import comedorapp.data.local.entity.PromocionEntity
import comedorapp.data.local.entity.UsuarioEntity

@Database(
    entities = [
        UsuarioEntity::class,
        CategoriaEntity::class,
        ProductoEntity::class,
        PromocionEntity::class,
        PromocionComponenteEntity::class,
        PedidoEntity::class,
        PedidoProductoEntity::class,
        PedidoPromocionEntity::class,
        PedidoPromocionComponenteEntity::class,
    ],
    version = 5,
    exportSchema = true,
)
@ConstructedBy(ComedorDatabaseConstructor::class)
abstract class ComedorDatabase : RoomDatabase() {
    abstract fun usuarioDao(): UsuarioDao
    abstract fun productoDao(): ProductoDao
    abstract fun pedidoDao(): PedidoDao
}

@Suppress("NO_ACTUAL_FOR_EXPECT", "EXPECT_ACTUAL_CLASSIFIERS_ARE_IN_BETA_WARNING")
expect object ComedorDatabaseConstructor : RoomDatabaseConstructor<ComedorDatabase> {
    override fun initialize(): ComedorDatabase
}
