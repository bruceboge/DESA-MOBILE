package ke.ac.dkut.desa.admin.core.network

import ke.ac.dkut.desa.admin.core.model.ApiEnvelope
import ke.ac.dkut.desa.admin.core.model.ArticleActionResponse
import ke.ac.dkut.desa.admin.core.model.AttendeesResponse
import ke.ac.dkut.desa.admin.core.model.AuditLogResponse
import ke.ac.dkut.desa.admin.core.model.LogoutResponse
import ke.ac.dkut.desa.admin.core.model.MediaUploadResponse
import ke.ac.dkut.desa.admin.core.model.MeetingsResponse
import ke.ac.dkut.desa.admin.core.model.MobileOverviewDto
import ke.ac.dkut.desa.admin.core.model.RecordsPageResponse
import ke.ac.dkut.desa.admin.core.model.SessionInfoResponse
import ke.ac.dkut.desa.admin.core.model.SingleMeetingResponse
import ke.ac.dkut.desa.admin.core.model.SingleRecordResponse
import ke.ac.dkut.desa.admin.core.model.TokenPairDto
import ke.ac.dkut.desa.admin.core.model.TrashMutationResponse
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import okhttp3.MultipartBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.HTTP
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

@Serializable
data class LoginRequest(
    val email: String,
    val password: String,
    val deviceLabel: String = "Android Admin"
)

@Serializable
data class RefreshRequest(
    val refreshToken: String,
    val deviceLabel: String = "Android Admin"
)

@Serializable
data class LogoutRequest(
    val allDevices: Boolean = false
)

@Serializable
data class CreateMeetingRequest(
    val title: String,
    val sessionDate: String,
    val opensAt: String,
    val closesAt: String,
    val location: String,
    val description: String = "",
    val status: String = "Open"
)

@Serializable
data class PatchMeetingRequest(
    val updates: JsonObject,
    val expectedUpdatedAt: String? = null
)

@Serializable
data class PatchRecordRequest(
    val recordType: String,
    val updates: JsonObject,
    val expectedUpdatedAt: String? = null
)

@Serializable
data class TrashRecordRequest(
    val recordType: String,
    val action: String // trash | restore | permanentDelete
)

@Serializable
data class ArticleStatusRequest(
    val status: String // Published | Pending Review
)

interface DesaAdminApiService {

    @POST("api/v1/mobile/admin/auth/login")
    suspend fun login(@Body body: LoginRequest): Response<ApiEnvelope<TokenPairDto>>

    @POST("api/v1/mobile/admin/auth/refresh")
    suspend fun refresh(@Body body: RefreshRequest): Response<ApiEnvelope<TokenPairDto>>

    @POST("api/v1/mobile/admin/auth/logout")
    suspend fun logout(@Body body: LogoutRequest): Response<ApiEnvelope<LogoutResponse>>

    @GET("api/v1/mobile/admin/auth/session")
    suspend fun getSession(): Response<ApiEnvelope<SessionInfoResponse>>

    @GET("api/v1/mobile/admin/overview")
    suspend fun getOverview(): Response<ApiEnvelope<MobileOverviewDto>>

    @GET("api/v1/mobile/admin/records")
    suspend fun getRecords(
        @Query("group") group: String,
        @Query("page") page: Int = 0,
        @Query("limit") limit: Int = 25,
        @Query("q") query: String? = null,
        @Query("status") status: String? = null,
        @Query("department") department: String? = null,
        @Query("sort") sort: String = "newest"
    ): Response<ApiEnvelope<RecordsPageResponse>>

    @POST("api/v1/mobile/admin/records")
    suspend fun createRecord(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: JsonObject
    ): Response<ApiEnvelope<SingleRecordResponse>>

    @GET("api/v1/mobile/admin/records/{id}")
    suspend fun getRecordDetail(
        @Path("id") id: String,
        @Query("recordType") recordType: String
    ): Response<ApiEnvelope<SingleRecordResponse>>

    @PATCH("api/v1/mobile/admin/records/{id}")
    suspend fun updateRecord(
        @Path("id") id: String,
        @Body body: PatchRecordRequest
    ): Response<ApiEnvelope<SingleRecordResponse>>

    @HTTP(method = "DELETE", path = "api/v1/mobile/admin/records/{id}", hasBody = true)
    suspend fun trashOrDeleteRecord(
        @Path("id") id: String,
        @Body body: TrashRecordRequest
    ): Response<ApiEnvelope<TrashMutationResponse>>

    @GET("api/v1/mobile/admin/meetings")
    suspend fun getMeetings(): Response<ApiEnvelope<MeetingsResponse>>

    @POST("api/v1/mobile/admin/meetings")
    suspend fun createMeeting(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: CreateMeetingRequest
    ): Response<ApiEnvelope<SingleMeetingResponse>>

    @PATCH("api/v1/mobile/admin/meetings/{id}")
    suspend fun updateMeeting(
        @Path("id") id: String,
        @Body body: PatchMeetingRequest
    ): Response<ApiEnvelope<SingleMeetingResponse>>

    @HTTP(method = "DELETE", path = "api/v1/mobile/admin/meetings/{id}")
    suspend fun trashMeeting(
        @Path("id") id: String
    ): Response<ApiEnvelope<JsonObject>>

    @GET("api/v1/mobile/admin/meetings/{id}/attendees")
    suspend fun getMeetingAttendees(
        @Path("id") id: String,
        @Query("q") query: String? = null,
        @Query("year") year: String? = null,
        @Query("verified") verified: Boolean? = null,
        @Query("page") page: Int = 0,
        @Query("limit") limit: Int = 50
    ): Response<ApiEnvelope<AttendeesResponse>>

    @PATCH("api/v1/mobile/admin/articles/{id}")
    suspend fun updateArticleStatus(
        @Path("id") id: String,
        @Body body: ArticleStatusRequest
    ): Response<ApiEnvelope<ArticleActionResponse>>

    @HTTP(method = "DELETE", path = "api/v1/mobile/admin/articles/{id}")
    suspend fun trashArticle(
        @Path("id") id: String
    ): Response<ApiEnvelope<ArticleActionResponse>>

    @Multipart
    @POST("api/v1/mobile/admin/media/upload")
    suspend fun uploadMedia(
        @Part file: MultipartBody.Part
    ): Response<ApiEnvelope<MediaUploadResponse>>

    @GET("api/v1/mobile/admin/audit")
    suspend fun getAuditEvents(
        @Query("page") page: Int = 0,
        @Query("limit") limit: Int = 30,
        @Query("actor") actor: String? = null,
        @Query("action") action: String? = null
    ): Response<ApiEnvelope<AuditLogResponse>>

    @GET("api/v1/mobile/admin/export")
    suspend fun exportCsv(
        @Query("group") group: String,
        @Query("meetingId") meetingId: String? = null
    ): Response<ResponseBody>
}
