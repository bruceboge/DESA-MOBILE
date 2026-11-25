package ke.ac.dkut.desa.admin.core.auth

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import ke.ac.dkut.desa.admin.core.model.TokenPairDto
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EncryptedTokenStore @Inject constructor(
    @ApplicationContext context: Context
) : TokenStore {

    private val prefs: SharedPreferences by lazy {
        createEncryptedPrefs(context)
    }

    private fun createEncryptedPrefs(context: Context): SharedPreferences {
        fun open(): SharedPreferences {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            return EncryptedSharedPreferences.create(
                context,
                PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }
        return try {
            open()
        } catch (_: Exception) {
            context.deleteSharedPreferences(PREFS_NAME)
            open()
        }
    }

    @Synchronized
    override fun readSession(): StoredSession? {
        val accessToken = prefs.getString(KEY_ACCESS_TOKEN, null) ?: return null
        val refreshToken = prefs.getString(KEY_REFRESH_TOKEN, null) ?: return null
        val email = prefs.getString(KEY_ADMIN_EMAIL, null) ?: return null
        val userId = prefs.getString(KEY_ADMIN_USER_ID, null) ?: return null
        val absExp = prefs.getString(KEY_ABSOLUTE_EXPIRES_AT, null) ?: return null
        val idleSeconds = prefs.getLong(KEY_IDLE_TIMEOUT_SECONDS, 900L)
        val lastUpdated = prefs.getLong(KEY_LAST_ACTIVITY_MS, 0L)
        return StoredSession(
            accessToken = accessToken,
            refreshToken = refreshToken,
            adminEmail = email,
            adminUserId = userId,
            absoluteExpiresAt = absExp,
            idleTimeoutSeconds = idleSeconds,
            lastUpdatedEpochMs = lastUpdated
        )
    }

    @Synchronized
    override fun saveTokenPair(tokenPair: TokenPairDto) {
        prefs.edit()
            .putString(KEY_ACCESS_TOKEN, tokenPair.accessToken)
            .putString(KEY_REFRESH_TOKEN, tokenPair.refreshToken)
            .putString(KEY_ADMIN_EMAIL, tokenPair.admin.email)
            .putString(KEY_ADMIN_USER_ID, tokenPair.admin.userId)
            .putString(KEY_ABSOLUTE_EXPIRES_AT, tokenPair.absoluteExpiresAt)
            .putLong(KEY_IDLE_TIMEOUT_SECONDS, tokenPair.idleTimeoutSeconds)
            .putLong(KEY_LAST_ACTIVITY_MS, System.currentTimeMillis())
            .commit()
    }

    @Synchronized
    override fun touchActivity(nowEpochMs: Long) {
        if (prefs.contains(KEY_ACCESS_TOKEN)) {
            prefs.edit().putLong(KEY_LAST_ACTIVITY_MS, nowEpochMs).apply()
        }
    }

    @Synchronized
    override fun clear() {
        prefs.edit().clear().commit()
    }

    private companion object {
        const val PREFS_NAME = "desa_admin_keystore_session"
        const val KEY_ACCESS_TOKEN = "access_token"
        const val KEY_REFRESH_TOKEN = "refresh_token"
        const val KEY_ADMIN_EMAIL = "admin_email"
        const val KEY_ADMIN_USER_ID = "admin_user_id"
        const val KEY_ABSOLUTE_EXPIRES_AT = "absolute_expires_at"
        const val KEY_IDLE_TIMEOUT_SECONDS = "idle_timeout_seconds"
        const val KEY_LAST_ACTIVITY_MS = "last_activity_ms"
    }
}
