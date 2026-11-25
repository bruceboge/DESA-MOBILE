package ke.ac.dkut.desa.admin.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class DesaErrorCode {
    UNAUTHORIZED,
    SESSION_EXPIRED,
    FORBIDDEN,
    RATE_LIMITED,
    VALIDATION_FAILED,
    NOT_FOUND,
    CONFLICT,
    PAYLOAD_TOO_LARGE,
    UNSUPPORTED_MEDIA_TYPE,
    SERVICE_UNAVAILABLE,
    INTERNAL_ERROR,
    NETWORK_OFFLINE,
    UNKNOWN;

    companion object {
        fun fromWire(code: String?): DesaErrorCode =
            entries.firstOrNull { it.name == code } ?: UNKNOWN
    }
}

@Serializable
data class ApiErrorPayload(
    val code: String,
    val message: String,
    val requestId: String? = null
)

@Serializable
data class ApiEnvelope<T>(
    val ok: Boolean,
    val data: T? = null,
    val error: ApiErrorPayload? = null,
    val timestamp: String? = null
)

sealed class AppResult<out T> {
    data class Success<T>(val data: T) : AppResult<T>()
    data class Failure(
        val code: DesaErrorCode,
        val message: String,
        val httpStatus: Int? = null,
        val retryAfterSeconds: Long? = null
    ) : AppResult<Nothing>()
}
