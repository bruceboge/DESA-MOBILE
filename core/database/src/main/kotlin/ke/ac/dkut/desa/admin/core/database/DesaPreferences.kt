package ke.ac.dkut.desa.admin.core.database

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.desaPrefsDataStore by preferencesDataStore(name = "desa_admin_preferences")

data class AdminPreferencesState(
    val biometricEnabled: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val lastSyncedEpochMs: Long = 0L
)

@Singleton
class DesaPreferences @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val LAST_SYNCED_EPOCH_MS = longPreferencesKey("last_synced_epoch_ms")
    }

    val state: Flow<AdminPreferencesState> = context.desaPrefsDataStore.data.map { prefs ->
        AdminPreferencesState(
            biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: false,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            lastSyncedEpochMs = prefs[Keys.LAST_SYNCED_EPOCH_MS] ?: 0L
        )
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.desaPrefsDataStore.edit { it[Keys.BIOMETRIC_ENABLED] = enabled }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.desaPrefsDataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun updateLastSynced(epochMs: Long = System.currentTimeMillis()) {
        context.desaPrefsDataStore.edit { it[Keys.LAST_SYNCED_EPOCH_MS] = epochMs }
    }

    suspend fun clearOnLogout() {
        context.desaPrefsDataStore.edit {
            it.remove(Keys.LAST_SYNCED_EPOCH_MS)
        }
    }
}
