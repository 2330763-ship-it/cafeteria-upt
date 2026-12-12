package comedorapp.data.local.database

import androidx.room.Room
import androidx.room.RoomDatabase
import comedorapp.platform.AndroidContextHolder

actual fun createDatabaseBuilder(): RoomDatabase.Builder<ComedorDatabase> {
    val context = AndroidContextHolder.applicationContext
    val dbFile = context.getDatabasePath("comedor.db")
    return Room.databaseBuilder<ComedorDatabase>(
        context = context,
        name = dbFile.absolutePath,
    )
}
