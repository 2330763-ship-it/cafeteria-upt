package comedorapp.data.local.database

import androidx.room.Room
import androidx.room.RoomDatabase
import java.io.File

actual fun createDatabaseBuilder(): RoomDatabase.Builder<ComedorDatabase> {
    val dbFile = File(System.getProperty("java.io.tmpdir"), "comedor.db")
    return Room.databaseBuilder<ComedorDatabase>(
        name = dbFile.absolutePath,
    )
}
