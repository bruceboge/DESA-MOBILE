package ke.ac.dkut.desa.admin.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class AdminProfile(
    val userId: String,
    val email: String
)

@Serializable
data class TokenPairDto(
    val accessToken: String,
    val refreshToken: String,
    val tokenType: String = "Bearer",
    val expiresInSeconds: Long,
    val idleTimeoutSeconds: Long,
    val absoluteExpiresAt: String,
    val admin: AdminProfile
)

@Serializable
data class SessionDetailsDto(
    val sessionFamilyId: String,
    val createdAt: String,
    val expiresAt: String,
    val absoluteExpiresAt: String,
    val idleTimeoutSeconds: Long,
    val deviceLabel: String? = null
)

@Serializable
data class SessionInfoResponse(
    val admin: AdminProfile,
    val session: SessionDetailsDto
)

@Serializable
data class LogoutResponse(
    val loggedOut: Boolean,
    val allDevices: Boolean
)

@Serializable
data class PaginationDto(
    val page: Int,
    val limit: Int,
    val total: Int,
    val hasMore: Boolean
)

@Serializable
data class DashboardStatsDto(
    val members: Int = 0,
    val pendingRegistrations: Int = 0,
    val pendingArticles: Int = 0,
    val newsEvents: Int = 0,
    val gallery: Int = 0,
    val contacts: Int = 0,
    val gala: Int = 0,
    val attendance: Int = 0,
    val meetings: Int = 0,
    val trashed: Int = 0
)

@Serializable
data class AuditActivityDto(
    val id: String = "",
    val actorEmail: String = "",
    val action: String = "",
    val resourceType: String = "",
    val resourceId: String? = null,
    val createdAt: String = ""
)

@Serializable
data class SheetsSyncStatusDto(
    val configured: Boolean = false,
    val lastAttemptAt: String? = null,
    val lastSuccessAt: String? = null,
    val lastStatus: String? = null,
    val message: String? = null
)

@Serializable
data class MeetingDto(
    val id: String,
    val title: String,
    val sessionDate: String,
    val opensAt: String,
    val closesAt: String,
    val location: String,
    val description: String = "",
    val status: String,
    val effectiveState: String,
    val createdAt: String,
    val updatedAt: String
)

@Serializable
data class MeetingsResponse(
    val timezone: String,
    val nairobiDate: String,
    val nairobiTime: String,
    val meetings: List<MeetingDto>
)

@Serializable
data class SingleMeetingResponse(
    val meeting: MeetingDto? = null
)

@Serializable
data class AttendanceRecordDto(
    val id: String,
    val regNumber: String,
    val fullName: String,
    val yearOfStudy: String,
    val sessionDate: String,
    val sessionTopic: String,
    val timestamp: String,
    val verified: Boolean,
    val createdAt: String = ""
)

@Serializable
data class AttendeesResponse(
    val meetingId: String,
    val attendees: List<AttendanceRecordDto>,
    val pagination: PaginationDto
)

@Serializable
data class MobileOverviewDto(
    val stats: DashboardStatsDto,
    val activeRollCallMeetings: List<MeetingDto> = emptyList(),
    val upcomingMeetings: List<MeetingDto> = emptyList(),
    val recentAttendance: List<AttendanceRecordDto> = emptyList(),
    val recentActivity: List<AuditActivityDto> = emptyList(),
    val sheetsSync: SheetsSyncStatusDto? = null
)

@Serializable
data class AdminRecordDto(
    val id: String,
    val recordType: String,
    val createdAt: String,
    val updatedAt: String,
    val trashedAt: String? = null,
    val summaryTitle: String,
    val summarySubtitle: String,
    val status: String? = null,
    val fields: JsonObject
)

@Serializable
data class RecordsPageResponse(
    val items: List<AdminRecordDto>,
    val pagination: PaginationDto
)

@Serializable
data class SingleRecordResponse(
    val record: AdminRecordDto? = null
)

@Serializable
data class TrashMutationResponse(
    val id: String,
    val recordType: String,
    val action: String,
    val completed: Boolean
)

@Serializable
data class ArticleActionResponse(
    val id: String,
    val status: String? = null,
    val trashed: Boolean? = null
)

@Serializable
data class MediaUploadResponse(
    val url: String,
    val pathname: String,
    val mimeType: String,
    val sizeBytes: Long
)

@Serializable
data class AuditLogResponse(
    val events: List<AuditActivityDto>,
    val pagination: PaginationDto
)
