package comedorapp.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import comedorapp.data.local.entity.UsuarioEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface UsuarioDao {
    @Query("SELECT * FROM usuarios LIMIT 1")
    fun observarUsuario(): Flow<UsuarioEntity?>

    @Query("SELECT * FROM usuarios LIMIT 1")
    suspend fun obtenerUsuario(): UsuarioEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardar(usuario: UsuarioEntity)

    @Query("DELETE FROM usuarios")
    suspend fun limpiar()
}
