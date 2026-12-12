package comedorapp.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import comedorapp.platform.AndroidContextHolder
import okio.Path.Companion.toPath

actual fun createDataStore(): DataStore<Preferences> {
    val context = AndroidContextHolder.applicationContext
    return PreferenceDataStoreFactory.createWithPath(
        produceFile = { context.filesDir.resolve(DATA_STORE_FILE_NAME).absolutePath.toPath() }
    )
}
