package nz.wellingtonevents.app.network

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first

/**
 * String storage over DataStore Preferences, the counterpart of the iOS `UserDefaults` the
 * repositories use. Keys are the iOS keys; values are JSON or `dd-MM-yyyy` strings.
 */
class PreferencesStore(private val dataStore: DataStore<Preferences>) {
    suspend fun getString(key: String): String? = dataStore.data.first()[stringPreferencesKey(key)]

    /** Writes every pair in one transaction. */
    suspend fun putStrings(vararg values: Pair<String, String>) {
        dataStore.edit { preferences ->
            values.forEach { (key, value) -> preferences[stringPreferencesKey(key)] = value }
        }
    }

    /** Atomically replaces the value at [key]; a null result removes it. */
    suspend fun update(key: String, transform: (String?) -> String?) {
        dataStore.edit { preferences ->
            val preferenceKey = stringPreferencesKey(key)
            val updated = transform(preferences[preferenceKey])
            if (updated == null) preferences.remove(preferenceKey) else preferences[preferenceKey] = updated
        }
    }
}
