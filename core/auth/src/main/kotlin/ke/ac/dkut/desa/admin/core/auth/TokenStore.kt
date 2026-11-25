package ke.ac.dkut.desa.admin.core.auth

import ke.ac.dkut.desa.admin.core.model.AdminProfile
import ke.ac.dkut.desa.admin.core.model.TokenPairDto

data class StoredSession(
    val accessToken: String,
    val refreshToken: String,
    val adminEmail: String,
    val adminUserId: String,
    val absoluteExpiresAt: String,
    val idleTimeoutSeconds: Long,
    val lastUpdatedEpochMs: Long
)

interface TokenStore {
    fun readSession(): StoredSession?
    fun saveTokenPair(tokenPair: TokenPairDto)
    fun touchActivity(nowEpochMs: Long = System.currentTimeMillis())
    fun clear()
    fun getAccessToken(): String? = readSession()?.accessToken
    fun getRefreshToken(): String? = readSession()?.refreshToken
    fun getAdminProfile(): AdminProfile? = readSession()?.let {
        AdminProfile(userId = it.adminUserId, email = it.adminEmail)
    }
}

object PreviewSessionConstants {
    const val PREVIEW_ACCESS_TOKEN = "desa-ui-preview-token"
}
