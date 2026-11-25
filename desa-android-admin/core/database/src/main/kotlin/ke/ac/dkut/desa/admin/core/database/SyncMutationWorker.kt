package ke.ac.dkut.desa.admin.core.database

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import ke.ac.dkut.desa.admin.core.auth.TokenStore
import ke.ac.dkut.desa.admin.core.model.AppResult
import ke.ac.dkut.desa.admin.core.model.DesaErrorCode
import ke.ac.dkut.desa.admin.core.network.ApiCallExecutor
import ke.ac.dkut.desa.admin.core.network.CreateMeetingRequest
import ke.ac.dkut.desa.admin.core.network.DesaAdminApiService
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.util.concurrent.TimeUnit

@HiltWorker
class SyncMutationWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val pendingMutationDao: PendingMutationDao,
    private val tokenStore: TokenStore,
    private val apiService: DesaAdminApiService,
    private val apiExecutor: ApiCallExecutor,
    private val json: Json
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        // Never attempt privileged mutations without an active session token
        if (tokenStore.getAccessToken().isNullOrBlank()) {
            return Result.failure()
        }

        val pending = pendingMutationDao.getPending()
        if (pending.isEmpty()) return Result.success()

        var shouldRetryLater = false

        for (item in pending) {
            val result = when (item.operationType) {
                "createMeeting" -> {
                    val req = runCatching {
                        json.decodeFromString(CreateMeetingRequest.serializer(), item.payloadJson)
                    }.getOrNull()
                    if (req == null) {
                        pendingMutationDao.markStatus(
                            item.idempotencyKey,
                            "FAILED",
                            "Corrupted queued meeting payload."
                        )
                        continue
                    }
                    apiExecutor.execute { apiService.createMeeting(item.idempotencyKey, req) }
                }

                "createNews", "createGalleryPhoto" -> {
                    val req = runCatching {
                        json.decodeFromString(JsonObject.serializer(), item.payloadJson)
                    }.getOrNull()
                    if (req == null) {
                        pendingMutationDao.markStatus(
                            item.idempotencyKey,
                            "FAILED",
                            "Corrupted queued content payload."
                        )
                        continue
                    }
                    apiExecutor.execute { apiService.createRecord(item.idempotencyKey, req) }
                }

                else -> {
                    pendingMutationDao.markStatus(
                        item.idempotencyKey,
                        "FAILED",
                        "Unsupported queued operation type."
                    )
                    continue
                }
            }

            when (result) {
                is AppResult.Success -> {
                    pendingMutationDao.deleteByKey(item.idempotencyKey)
                }

                is AppResult.Failure -> {
                    when (result.code) {
                        DesaErrorCode.CONFLICT -> {
                            pendingMutationDao.markStatus(
                                item.idempotencyKey,
                                "CONFLICT",
                                result.message
                            )
                        }

                        DesaErrorCode.VALIDATION_FAILED,
                        DesaErrorCode.FORBIDDEN -> {
                            pendingMutationDao.markStatus(
                                item.idempotencyKey,
                                "FAILED",
                                result.message
                            )
                        }

                        DesaErrorCode.UNAUTHORIZED,
                        DesaErrorCode.SESSION_EXPIRED -> {
                            // Wait for administrator to re-authenticate explicitly
                            return Result.failure()
                        }

                        DesaErrorCode.NETWORK_OFFLINE,
                        DesaErrorCode.SERVICE_UNAVAILABLE,
                        DesaErrorCode.RATE_LIMITED -> {
                            shouldRetryLater = true
                        }

                        else -> {
                            if (item.attemptCount >= 4) {
                                pendingMutationDao.markStatus(
                                    item.idempotencyKey,
                                    "FAILED",
                                    result.message
                                )
                            } else {
                                shouldRetryLater = true
                            }
                        }
                    }
                }
            }
        }

        return if (shouldRetryLater) Result.retry() else Result.success()
    }

    companion object {
        private const val UNIQUE_SYNC_WORK = "desa_admin_mutation_sync"

        fun enqueue(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<SyncMutationWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_SYNC_WORK,
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                request
            )
        }
    }
}
