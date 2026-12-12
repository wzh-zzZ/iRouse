package app.irouse.android

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringSetPreferencesKey
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Only the local dates of stamped prints are stored. Available during Direct Boot. */
internal class Postmarks(context: Context, private val scope: CoroutineScope) {
    private val key = stringSetPreferencesKey("dates")
    private val store = PreferenceDataStoreFactory.create(scope = scope) {
        // preferencesDataStoreFile() goes through applicationContext, which would switch
        // back to credential storage and break a result shown before the first unlock.
        File(context.createDeviceProtectedStorageContext().filesDir, "datastore/postmarks.preferences_pb")
    }
    val dates = store.data.catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it[key].orEmpty() }
        .stateIn(scope, SharingStarted.Lazily, emptySet())

    fun stamp(day: Long) {
        scope.launch {
            try {
                store.edit { it[key] = it[key].orEmpty() + day.toString() }
            } catch (_: IOException) {
                // Keep the wake-up record usable. A tap on the print can retry the stamp later.
            }
        }
    }
}
