package comedorapp.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import okio.Path.Companion.toPath
import java.io.File

actual fun createDataStore(): DataStore<Preferences> {
    val file = File(System.getProperty("java.io.tmpdir"), DATA_STORE_FILE_NAME)
    return PreferenceDataStoreFactory.createWithPath(produceFile = { file.absolutePath.toPath() })
}
