package ke.ac.dkut.desa.admin.core.auth

import ke.ac.dkut.desa.admin.core.model.ApiEnvelope
import ke.ac.dkut.desa.admin.core.model.TokenPairDto
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Authenticator
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Route
import javax.inject.Named
import javax.inject.Inject

@Serializable
private data class RefreshRequestPayload(
    @SerialName("refreshToken") val refreshToken: String,
    @SerialName("deviceLabel") val deviceLabel: String
)

/**
 * Thread-safe single-flight OkHttp Authenticator implementing strict refresh-token rotation.
 * Purges stored credentials and triggers forced re-login on 401/SESSION_EXPIRED.
 */
class TokenRefreshAuthenticator @Inject constructor(
    private val tokenStore: TokenStore,
    private val authEventBus: AuthEventBus,
    @Named("baseUrl") private val baseUrl: String,
    @Named("refreshHttpClient") private val refreshHttpClient: OkHttpClient,
    private val json: Json
) : Authenticator {

    private val lock = Any()

    override fun authenticate(route: Route?, response: Response): Request? {
        val path = response.request.url.encodedPath
        if (path.endsWith("/auth/login") || path.endsWith("/auth/refresh")) {
            return null
        }

        if (responseCount(response) >= 2) {
            return null
        }

        val requestToken = response.request.header("Authorization")?.removePrefix("Bearer ")?.trim()

        synchronized(lock) {
            val currentSession = tokenStore.readSession() ?: run {
                authEventBus.emit(AuthEvent.SessionExpired("Your administrator session has expired."))
                return null
            }

            // Another concurrent request already rotated the token pair
            if (!requestToken.isNullOrBlank() && currentSession.accessToken != requestToken) {
                return response.request.newBuilder()
                    .header("Authorization", "Bearer ${currentSession.accessToken}")
                    .build()
            }

            val rotated = performRefresh(currentSession.refreshToken)
            return if (rotated != null) {
                tokenStore.saveTokenPair(rotated)
                response.request.newBuilder()
                    .header("Authorization", "Bearer ${rotated.accessToken}")
                    .build()
            } else {
                tokenStore.clear()
                authEventBus.emit(
                    AuthEvent.SessionExpired("Session expired or revoked. Sign in again.")
                )
                null
            }
        }
    }

    private fun performRefresh(refreshToken: String): TokenPairDto? {
        val cleanBase = baseUrl.trimEnd('/')
        val payload = json.encodeToString(
            RefreshRequestPayload.serializer(),
            RefreshRequestPayload(refreshToken = refreshToken, deviceLabel = "Android Admin")
        )
        val req = Request.Builder()
            .url("$cleanBase/api/v1/mobile/admin/auth/refresh")
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        return runCatching {
            refreshHttpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val body = res.body?.string() ?: return@use null
                val envelope = json.decodeFromString<ApiEnvelope<TokenPairDto>>(body)
                if (envelope.ok) envelope.data else null
            }
        }.getOrNull()
    }

    private fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }
}
