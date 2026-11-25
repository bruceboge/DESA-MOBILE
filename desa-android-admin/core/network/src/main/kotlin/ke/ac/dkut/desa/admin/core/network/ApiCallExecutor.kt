package ke.ac.dkut.desa.admin.core.network

import ke.ac.dkut.desa.admin.core.model.ApiEnvelope
import ke.ac.dkut.desa.admin.core.model.AppResult
import ke.ac.dkut.desa.admin.core.model.DesaErrorCode
import kotlinx.serialization.json.Json
import retrofit2.Response
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ApiCallExecutor @Inject constructor(
    private val json: Json
) {

    suspend fun <T> execute(call: suspend () -> Response<ApiEnvelope<T>>): AppResult<T> {
        return try {
            val response = call()
            if (response.isSuccessful) {
                val body = response.body()
                val data = body?.data
                if (body?.ok == true && data != null) {
                    AppResult.Success(data)
                } else {
                    val code = DesaErrorCode.fromWire(body?.error?.code)
                    AppResult.Failure(
                        code = code,
                        message = body?.error?.message ?: "Unexpected server response.",
                        httpStatus = response.code()
                    )
                }
            } else {
                parseErrorResponse(response)
            }
        } catch (_: IOException) {
            AppResult.Failure(
                code = DesaErrorCode.NETWORK_OFFLINE,
                message = "No internet connection or server unreachable."
            )
        } catch (_: Exception) {
            AppResult.Failure(
                code = DesaErrorCode.UNKNOWN,
                message = "Could not complete administrator request."
            )
        }
    }

    private fun <T> parseErrorResponse(response: Response<ApiEnvelope<T>>): AppResult.Failure {
        val rawError = runCatching { response.errorBody()?.string() }.getOrNull()
        val parsed = if (!rawError.isNullOrBlank()) {
            runCatching { json.decodeFromString<ApiEnvelope<Unit>>(rawError) }.getOrNull()
        } else {
            null
        }
        val wireCode = parsed?.error?.code
        val code = when {
            wireCode != null -> DesaErrorCode.fromWire(wireCode)
            response.code() == 401 -> DesaErrorCode.UNAUTHORIZED
            response.code() == 403 -> DesaErrorCode.FORBIDDEN
            response.code() == 404 -> DesaErrorCode.NOT_FOUND
            response.code() == 409 -> DesaErrorCode.CONFLICT
            response.code() == 413 -> DesaErrorCode.PAYLOAD_TOO_LARGE
            response.code() == 415 -> DesaErrorCode.UNSUPPORTED_MEDIA_TYPE
            response.code() == 429 -> DesaErrorCode.RATE_LIMITED
            response.code() == 503 -> DesaErrorCode.SERVICE_UNAVAILABLE
            else -> DesaErrorCode.INTERNAL_ERROR
        }
        val retryAfter = response.headers()["Retry-After"]?.toLongOrNull()
        val message = parsed?.error?.message ?: when (code) {
            DesaErrorCode.RATE_LIMITED -> "Too many requests. Please wait before retrying."
            DesaErrorCode.SESSION_EXPIRED,
            DesaErrorCode.UNAUTHORIZED -> "Your administrator session is no longer valid."
            DesaErrorCode.CONFLICT -> "This item changed on the server. Refresh to reconcile."
            else -> "Server returned HTTP ${response.code()}."
        }
        return AppResult.Failure(
            code = code,
            message = message,
            httpStatus = response.code(),
            retryAfterSeconds = retryAfter
        )
    }
}
