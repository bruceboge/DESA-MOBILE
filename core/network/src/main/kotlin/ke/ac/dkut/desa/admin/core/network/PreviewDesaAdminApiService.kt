package ke.ac.dkut.desa.admin.core.network

import ke.ac.dkut.desa.admin.core.auth.PreviewSessionConstants
import ke.ac.dkut.desa.admin.core.auth.TokenStore
import ke.ac.dkut.desa.admin.core.model.AdminProfile
import ke.ac.dkut.desa.admin.core.model.AdminRecordDto
import ke.ac.dkut.desa.admin.core.model.ApiEnvelope
import ke.ac.dkut.desa.admin.core.model.ArticleActionResponse
import ke.ac.dkut.desa.admin.core.model.AttendanceRecordDto
import ke.ac.dkut.desa.admin.core.model.AttendeesResponse
import ke.ac.dkut.desa.admin.core.model.AuditActivityDto
import ke.ac.dkut.desa.admin.core.model.AuditLogResponse
import ke.ac.dkut.desa.admin.core.model.DashboardStatsDto
import ke.ac.dkut.desa.admin.core.model.LogoutResponse
import ke.ac.dkut.desa.admin.core.model.MediaUploadResponse
import ke.ac.dkut.desa.admin.core.model.MeetingDto
import ke.ac.dkut.desa.admin.core.model.MeetingsResponse
import ke.ac.dkut.desa.admin.core.model.MobileOverviewDto
import ke.ac.dkut.desa.admin.core.model.NairobiTimeUtils
import ke.ac.dkut.desa.admin.core.model.PaginationDto
import ke.ac.dkut.desa.admin.core.model.RecordsPageResponse
import ke.ac.dkut.desa.admin.core.model.SessionDetailsDto
import ke.ac.dkut.desa.admin.core.model.SessionInfoResponse
import ke.ac.dkut.desa.admin.core.model.SheetsSyncStatusDto
import ke.ac.dkut.desa.admin.core.model.SingleMeetingResponse
import ke.ac.dkut.desa.admin.core.model.SingleRecordResponse
import ke.ac.dkut.desa.admin.core.model.TokenPairDto
import ke.ac.dkut.desa.admin.core.model.TrashMutationResponse
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response
import java.util.UUID

/**
 * Shared mock data fixtures used both by [PreviewDesaAdminApiService] (runtime Demo Mode)
 * and Jetpack Compose IDE `@Preview` functions.
 */
object PreviewDesaMockData {
    const val DEFAULT_DATE = "2026-11-25"

    fun sampleMeetings(today: String = DEFAULT_DATE): List<MeetingDto> = listOf(
        MeetingDto(
            id = "mtg-001",
            title = "DESA General Assembly & Roll Call",
            sessionDate = today,
            opensAt = "00:00",
            closesAt = "23:59",
            location = "DeKUT Engineering Complex LT 1",
            description = "Semester general assembly and engineering project showcase briefing.",
            status = "Open",
            effectiveState = "Open",
            createdAt = "2026-11-20T08:00:00Z",
            updatedAt = "2026-11-25T09:00:00Z"
        ),
        MeetingDto(
            id = "mtg-002",
            title = "Executive Council & Class Reps Sync",
            sessionDate = today,
            opensAt = "17:00",
            closesAt = "19:00",
            location = "Freedom Hall",
            description = "Budget sign-off for Innovation Week and Gala logistics.",
            status = "Scheduled",
            effectiveState = "Scheduled",
            createdAt = "2026-11-18T10:30:00Z",
            updatedAt = "2026-11-22T14:15:00Z"
        )
    )

    fun sampleAttendees(today: String = DEFAULT_DATE): List<AttendanceRecordDto> = listOf(
        AttendanceRecordDto(
            id = "att-001",
            regNumber = "E021-01-1420/2023",
            fullName = "Grace Wanjiku",
            yearOfStudy = "Year 3",
            sessionDate = today,
            sessionTopic = "DESA General Assembly & Roll Call",
            timestamp = "${today}T10:14:00+03:00",
            verified = true
        ),
        AttendanceRecordDto(
            id = "att-002",
            regNumber = "E022-01-0871/2024",
            fullName = "Brian Kiprotich",
            yearOfStudy = "Year 2",
            sessionDate = today,
            sessionTopic = "DESA General Assembly & Roll Call",
            timestamp = "${today}T10:18:00+03:00",
            verified = true
        ),
        AttendanceRecordDto(
            id = "att-003",
            regNumber = "E025-01-2104/2025",
            fullName = "Faith Mutheu",
            yearOfStudy = "Year 1",
            sessionDate = today,
            sessionTopic = "DESA General Assembly & Roll Call",
            timestamp = "${today}T10:25:00+03:00",
            verified = false
        )
    )

    fun sampleAuditEvents(today: String = DEFAULT_DATE): List<AuditActivityDto> = listOf(
        AuditActivityDto(
            id = "aud-001",
            actorEmail = "secretariat.preview@dkut.ac.ke",
            action = "OPEN_ROLL_CALL",
            resourceType = "meeting",
            resourceId = "mtg-001",
            createdAt = "${today}T08:05:00+03:00"
        ),
        AuditActivityDto(
            id = "aud-002",
            actorEmail = "secretariat.preview@dkut.ac.ke",
            action = "APPROVE_ARTICLE",
            resourceType = "article",
            resourceId = "art-002",
            createdAt = "2026-11-24T16:42:00+03:00"
        )
    )

    fun overview(
        today: String = DEFAULT_DATE,
        meetings: List<MeetingDto> = sampleMeetings(today),
        trashedCount: Int = 0
    ): MobileOverviewDto = MobileOverviewDto(
        stats = DashboardStatsDto(
            members = 148,
            pendingRegistrations = 6,
            pendingArticles = 3,
            newsEvents = 12,
            gallery = 28,
            contacts = 4,
            gala = 34,
            attendance = 89,
            meetings = meetings.size,
            trashed = trashedCount
        ),
        activeRollCallMeetings = meetings.filter { it.status == "Open" },
        upcomingMeetings = meetings.filter { it.status != "Open" },
        recentAttendance = sampleAttendees(today),
        recentActivity = sampleAuditEvents(today),
        sheetsSync = SheetsSyncStatusDto(
            configured = false,
            lastStatus = "Preview Mode",
            message = "Local UI preview data active. Connect your DESA backend for live Supabase & Sheets sync."
        )
    )
}

/**
 * Delegates to the real Retrofit backend service unless the user explicitly entered
 * local UI Preview Mode via the login screen.
 */
class PreviewDesaAdminApiService(
    private val real: DesaAdminApiService,
    private val tokenStore: TokenStore
) : DesaAdminApiService {

    private fun isPreview(): Boolean =
        tokenStore.getAccessToken() == PreviewSessionConstants.PREVIEW_ACCESS_TOKEN

    private val today = NairobiTimeUtils.currentDate()

    private val sampleMeetings = PreviewDesaMockData.sampleMeetings(today).toMutableList()

    private val sampleAttendees = PreviewDesaMockData.sampleAttendees(today)

    private val sampleRecords = mutableMapOf(
        "members" to mutableListOf(
            AdminRecordDto(
                id = "mem-001",
                recordType = "membership",
                createdAt = "2026-10-01T08:00:00Z",
                updatedAt = "2026-11-10T09:00:00Z",
                summaryTitle = "Grace Wanjiku",
                summarySubtitle = "E021-01-1420/2023 • Mechanical Engineering • Year 3",
                status = "Active",
                fields = buildJsonObject {
                    put("regNumber", "E021-01-1420/2023")
                    put("department", "Mechanical Engineering")
                    put("yearOfStudy", "Year 3")
                    put("membershipStatus", "Active")
                    put("paymentStatus", "Paid")
                }
            ),
            AdminRecordDto(
                id = "mem-002",
                recordType = "membership",
                createdAt = "2026-10-03T11:20:00Z",
                updatedAt = "2026-11-12T15:00:00Z",
                summaryTitle = "Brian Kiprotich",
                summarySubtitle = "E022-01-0871/2024 • Electrical & Electronic Eng. • Year 2",
                status = "Pending",
                fields = buildJsonObject {
                    put("regNumber", "E022-01-0871/2024")
                    put("department", "Electrical & Electronic Engineering")
                    put("yearOfStudy", "Year 2")
                    put("membershipStatus", "Pending")
                    put("paymentStatus", "Unpaid")
                }
            )
        ),
        "registrations" to mutableListOf(
            AdminRecordDto(
                id = "reg-001",
                recordType = "registration",
                createdAt = "2026-11-23T09:40:00Z",
                updatedAt = "2026-11-23T09:40:00Z",
                summaryTitle = "Faith Mutheu",
                summarySubtitle = "E025-01-2104/2025 • Civil Engineering • Year 1",
                status = "Pending",
                fields = buildJsonObject {
                    put("regNumber", "E025-01-2104/2025")
                    put("department", "Civil Engineering")
                    put("yearOfStudy", "Year 1")
                    put("membershipStatus", "Pending")
                    put("paymentStatus", "Unpaid")
                }
            )
        ),
        "contacts" to mutableListOf(
            AdminRecordDto(
                id = "cnt-001",
                recordType = "contact",
                createdAt = "2026-11-24T13:10:00Z",
                updatedAt = "2026-11-24T13:10:00Z",
                summaryTitle = "Lab Access Schedule Inquiry",
                summarySubtitle = "Submitted via DESA Portal • Mechatronics",
                status = "Pending",
                fields = buildJsonObject {
                    put("subject", "Lab Access Schedule Inquiry")
                    put("category", "Academic Support")
                    put("status", "Pending")
                }
            )
        ),
        "gala" to mutableListOf(
            AdminRecordDto(
                id = "gal-001",
                recordType = "gala",
                createdAt = "2026-11-21T16:00:00Z",
                updatedAt = "2026-11-22T11:00:00Z",
                summaryTitle = "Kevin Otieno • VIP Table Ticket",
                summarySubtitle = "M-Pesa Ref: SJK84L29QP • KES 1,500",
                status = "Pending verification",
                fields = buildJsonObject {
                    put("ticketTier", "VIP Table")
                    put("paymentStatus", "Pending verification")
                    put("mpesaRef", "SJK84L29QP")
                }
            )
        ),
        "articles" to mutableListOf(
            AdminRecordDto(
                id = "art-001",
                recordType = "article",
                createdAt = "2026-11-24T07:30:00Z",
                updatedAt = "2026-11-24T07:30:00Z",
                summaryTitle = "Solar Microgrid Prototyping at DeKUT",
                summarySubtitle = "By Grace Wanjiku • Renewable Energy",
                status = "Pending Review",
                fields = buildJsonObject {
                    put("title", "Solar Microgrid Prototyping at DeKUT")
                    put("author", "Grace Wanjiku")
                    put("category", "Renewable Energy")
                    put("status", "Pending Review")
                    put(
                        "content",
                        "A student-led engineering team designed and tested a modular DC microgrid controller for rural campus labs."
                    )
                }
            ),
            AdminRecordDto(
                id = "art-002",
                recordType = "article",
                createdAt = "2026-11-15T12:00:00Z",
                updatedAt = "2026-11-18T15:20:00Z",
                summaryTitle = "Robotics Hackathon Recap 2026",
                summarySubtitle = "By DESA Tech Desk • Innovation",
                status = "Published",
                fields = buildJsonObject {
                    put("title", "Robotics Hackathon Recap 2026")
                    put("author", "DESA Tech Desk")
                    put("category", "Innovation")
                    put("status", "Published")
                    put(
                        "content",
                        "Over 90 DeKUT engineering students collaborated across 18 teams to build autonomous campus delivery prototypes."
                    )
                }
            )
        ),
        "news" to mutableListOf(
            AdminRecordDto(
                id = "nws-001",
                recordType = "news",
                createdAt = "2026-11-19T09:00:00Z",
                updatedAt = "2026-11-19T09:00:00Z",
                summaryTitle = "Annual Engineering Innovation Week",
                summarySubtitle = "DeKUT Main Campus • Upcoming Event",
                status = "Published",
                fields = buildJsonObject {
                    put("title", "Annual Engineering Innovation Week")
                    put("type", "event")
                    put("location", "DeKUT Main Campus")
                }
            )
        ),
        "gallery" to mutableListOf(
            AdminRecordDto(
                id = "galp-001",
                recordType = "gallery",
                createdAt = "2026-11-14T14:00:00Z",
                updatedAt = "2026-11-14T14:00:00Z",
                summaryTitle = "CAD & Fabrication Workshop",
                summarySubtitle = "School of Engineering • Workshops",
                status = "Published",
                fields = buildJsonObject {
                    put("title", "CAD & Fabrication Workshop")
                    put("department", "School of Engineering")
                }
            )
        ),
        "attendance" to mutableListOf(
            AdminRecordDto(
                id = "att-rec-001",
                recordType = "attendance",
                createdAt = "2026-11-25T10:14:00Z",
                updatedAt = "2026-11-25T10:14:00Z",
                summaryTitle = "Grace Wanjiku (E021-01-1420/2023)",
                summarySubtitle = "DESA General Assembly & Roll Call • Verified",
                status = "Verified",
                fields = buildJsonObject {
                    put("regNumber", "E021-01-1420/2023")
                    put("yearOfStudy", "Year 3")
                }
            )
        ),
        "meetings" to mutableListOf(),
        "trash" to mutableListOf()
    )

    private val sampleAuditEvents = listOf(
        AuditActivityDto(
            id = "aud-001",
            actorEmail = "secretariat.preview@dkut.ac.ke",
            action = "OPEN_ROLL_CALL",
            resourceType = "meeting",
            resourceId = "mtg-001",
            createdAt = "${today}T08:05:00+03:00"
        ),
        AuditActivityDto(
            id = "aud-002",
            actorEmail = "secretariat.preview@dkut.ac.ke",
            action = "APPROVE_ARTICLE",
            resourceType = "article",
            resourceId = "art-002",
            createdAt = "2026-11-24T16:42:00+03:00"
        )
    )

    private fun <T> ok(data: T): Response<ApiEnvelope<T>> =
        Response.success(ApiEnvelope(ok = true, data = data, timestamp = "${today}T12:00:00Z"))

    override suspend fun login(body: LoginRequest): Response<ApiEnvelope<TokenPairDto>> =
        real.login(body)

    override suspend fun refresh(body: RefreshRequest): Response<ApiEnvelope<TokenPairDto>> =
        real.refresh(body)

    override suspend fun logout(body: LogoutRequest): Response<ApiEnvelope<LogoutResponse>> {
        if (!isPreview()) return real.logout(body)
        return ok(LogoutResponse(loggedOut = true, allDevices = body.allDevices))
    }

    override suspend fun getSession(): Response<ApiEnvelope<SessionInfoResponse>> {
        if (!isPreview()) return real.getSession()
        return ok(
            SessionInfoResponse(
                admin = AdminProfile(
                    userId = "preview-admin",
                    email = "secretariat.preview@dkut.ac.ke"
                ),
                session = SessionDetailsDto(
                    sessionFamilyId = "preview-session",
                    createdAt = "${today}T08:00:00Z",
                    expiresAt = "${today}T16:00:00Z",
                    absoluteExpiresAt = "2099-12-31T23:59:59Z",
                    idleTimeoutSeconds = 3600L,
                    deviceLabel = "Local UI Preview Mode"
                )
            )
        )
    }

    override suspend fun getOverview(): Response<ApiEnvelope<MobileOverviewDto>> {
        if (!isPreview()) return real.getOverview()
        return ok(
            MobileOverviewDto(
                stats = DashboardStatsDto(
                    members = 148,
                    pendingRegistrations = 6,
                    pendingArticles = 3,
                    newsEvents = 12,
                    gallery = 28,
                    contacts = 4,
                    gala = 34,
                    attendance = 89,
                    meetings = sampleMeetings.size,
                    trashed = sampleRecords["trash"]?.size ?: 0
                ),
                activeRollCallMeetings = sampleMeetings.filter { it.status == "Open" },
                upcomingMeetings = sampleMeetings.filter { it.status != "Open" },
                recentAttendance = sampleAttendees,
                recentActivity = sampleAuditEvents,
                sheetsSync = SheetsSyncStatusDto(
                    configured = false,
                    lastStatus = "Preview Mode",
                    message = "Local UI preview data active. Connect your DESA backend for live Supabase & Sheets sync."
                )
            )
        )
    }

    override suspend fun getRecords(
        group: String,
        page: Int,
        limit: Int,
        query: String?,
        status: String?,
        department: String?,
        sort: String
    ): Response<ApiEnvelope<RecordsPageResponse>> {
        if (!isPreview()) return real.getRecords(group, page, limit, query, status, department, sort)
        val source = if (group == "meetings") {
            sampleMeetings.map { m ->
                AdminRecordDto(
                    id = m.id,
                    recordType = "meeting",
                    createdAt = m.createdAt,
                    updatedAt = m.updatedAt,
                    summaryTitle = m.title,
                    summarySubtitle = "${m.sessionDate} • ${m.opensAt}–${m.closesAt} EAT • ${m.location}",
                    status = m.effectiveState,
                    fields = buildJsonObject {
                        put("title", m.title)
                        put("location", m.location)
                        put("status", m.status)
                    }
                )
            }
        } else {
            sampleRecords[group].orEmpty()
        }

        val filtered = source.filter { item ->
            val qOk = query.isNullOrBlank() ||
                item.summaryTitle.contains(query, ignoreCase = true) ||
                item.summarySubtitle.contains(query, ignoreCase = true)
            val sOk = status.isNullOrBlank() ||
                (item.status?.equals(status, ignoreCase = true) == true)
            qOk && sOk
        }

        return ok(
            RecordsPageResponse(
                items = filtered,
                pagination = PaginationDto(
                    page = page,
                    limit = limit,
                    total = filtered.size,
                    hasMore = false
                )
            )
        )
    }

    override suspend fun createRecord(
        idempotencyKey: String,
        body: JsonObject
    ): Response<ApiEnvelope<SingleRecordResponse>> {
        if (!isPreview()) return real.createRecord(idempotencyKey, body)
        val action = body["action"]?.jsonPrimitive?.content.orEmpty()
        val title = body["title"]?.jsonPrimitive?.content ?: "Preview Item"
        val group = if (action == "createGalleryPhoto") "gallery" else "news"
        val created = AdminRecordDto(
            id = "preview-${UUID.randomUUID().toString().take(6)}",
            recordType = if (group == "gallery") "gallery" else "news",
            createdAt = "${today}T12:00:00Z",
            updatedAt = "${today}T12:00:00Z",
            summaryTitle = title,
            summarySubtitle = "Added in UI Preview Mode",
            status = "Published",
            fields = body
        )
        sampleRecords.getOrPut(group) { mutableListOf() }.add(0, created)
        return ok(SingleRecordResponse(record = created))
    }

    override suspend fun getRecordDetail(
        id: String,
        recordType: String
    ): Response<ApiEnvelope<SingleRecordResponse>> {
        if (!isPreview()) return real.getRecordDetail(id, recordType)
        val found = sampleRecords.values.flatten().firstOrNull { it.id == id }
        return ok(SingleRecordResponse(record = found))
    }

    override suspend fun updateRecord(
        id: String,
        body: PatchRecordRequest
    ): Response<ApiEnvelope<SingleRecordResponse>> {
        if (!isPreview()) return real.updateRecord(id, body)
        sampleRecords.values.forEach { list ->
            val idx = list.indexOfFirst { it.id == id }
            if (idx >= 0) {
                val existing = list[idx]
                val nextStatus = body.updates["status"]?.jsonPrimitive?.content
                    ?: body.updates["membershipStatus"]?.jsonPrimitive?.content
                    ?: body.updates["paymentStatus"]?.jsonPrimitive?.content
                    ?: existing.status
                val updated = existing.copy(
                    status = nextStatus,
                    updatedAt = "${today}T12:05:00Z"
                )
                list[idx] = updated
                return ok(SingleRecordResponse(record = updated))
            }
        }
        return ok(SingleRecordResponse(record = null))
    }

    override suspend fun trashOrDeleteRecord(
        id: String,
        body: TrashRecordRequest
    ): Response<ApiEnvelope<TrashMutationResponse>> {
        if (!isPreview()) return real.trashOrDeleteRecord(id, body)
        when (body.action) {
            "trash" -> {
                sampleRecords.forEach { (group, list) ->
                    if (group != "trash") {
                        val match = list.firstOrNull { it.id == id }
                        if (match != null) {
                            list.remove(match)
                            sampleRecords.getOrPut("trash") { mutableListOf() }
                                .add(0, match.copy(trashedAt = "${today}T12:00:00Z"))
                        }
                    }
                }
            }

            "restore" -> {
                val trashList = sampleRecords["trash"]
                val match = trashList?.firstOrNull { it.id == id }
                if (match != null) {
                    trashList.remove(match)
                    sampleRecords.getOrPut("members") { mutableListOf() }
                        .add(0, match.copy(trashedAt = null))
                }
            }

            "permanentDelete" -> {
                sampleRecords["trash"]?.removeAll { it.id == id }
            }
        }
        return ok(
            TrashMutationResponse(
                id = id,
                recordType = body.recordType,
                action = body.action,
                completed = true
            )
        )
    }

    override suspend fun getMeetings(): Response<ApiEnvelope<MeetingsResponse>> {
        if (!isPreview()) return real.getMeetings()
        return ok(
            MeetingsResponse(
                timezone = "Africa/Nairobi",
                nairobiDate = NairobiTimeUtils.currentDate(),
                nairobiTime = NairobiTimeUtils.currentTime(),
                meetings = sampleMeetings.toList()
            )
        )
    }

    override suspend fun createMeeting(
        idempotencyKey: String,
        body: CreateMeetingRequest
    ): Response<ApiEnvelope<SingleMeetingResponse>> {
        if (!isPreview()) return real.createMeeting(idempotencyKey, body)
        val created = MeetingDto(
            id = "mtg-${UUID.randomUUID().toString().take(6)}",
            title = body.title,
            sessionDate = body.sessionDate,
            opensAt = body.opensAt,
            closesAt = body.closesAt,
            location = body.location,
            description = body.description,
            status = body.status,
            effectiveState = NairobiTimeUtils.computeEffectiveState(
                body.status,
                body.sessionDate,
                body.opensAt,
                body.closesAt
            ),
            createdAt = "${today}T12:00:00Z",
            updatedAt = "${today}T12:00:00Z"
        )
        sampleMeetings.add(0, created)
        return ok(SingleMeetingResponse(meeting = created))
    }

    override suspend fun updateMeeting(
        id: String,
        body: PatchMeetingRequest
    ): Response<ApiEnvelope<SingleMeetingResponse>> {
        if (!isPreview()) return real.updateMeeting(id, body)
        val idx = sampleMeetings.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val cur = sampleMeetings[idx]
            val nextStatus = body.updates["status"]?.jsonPrimitive?.content ?: cur.status
            val updated = cur.copy(
                title = body.updates["title"]?.jsonPrimitive?.content ?: cur.title,
                sessionDate = body.updates["sessionDate"]?.jsonPrimitive?.content ?: cur.sessionDate,
                opensAt = body.updates["opensAt"]?.jsonPrimitive?.content ?: cur.opensAt,
                closesAt = body.updates["closesAt"]?.jsonPrimitive?.content ?: cur.closesAt,
                location = body.updates["location"]?.jsonPrimitive?.content ?: cur.location,
                description = body.updates["description"]?.jsonPrimitive?.content ?: cur.description,
                status = nextStatus,
                effectiveState = nextStatus,
                updatedAt = "${today}T12:05:00Z"
            )
            sampleMeetings[idx] = updated
            return ok(SingleMeetingResponse(meeting = updated))
        }
        return ok(SingleMeetingResponse(meeting = null))
    }

    override suspend fun trashMeeting(id: String): Response<ApiEnvelope<JsonObject>> {
        if (!isPreview()) return real.trashMeeting(id)
        sampleMeetings.removeAll { it.id == id }
        return ok(buildJsonObject { put("trashed", true) })
    }

    override suspend fun getMeetingAttendees(
        id: String,
        query: String?,
        year: String?,
        verified: Boolean?,
        page: Int,
        limit: Int
    ): Response<ApiEnvelope<AttendeesResponse>> {
        if (!isPreview()) return real.getMeetingAttendees(id, query, year, verified, page, limit)
        val filtered = sampleAttendees.filter { att ->
            val qOk = query.isNullOrBlank() ||
                att.fullName.contains(query, ignoreCase = true) ||
                att.regNumber.contains(query, ignoreCase = true)
            val yOk = year.isNullOrBlank() || att.yearOfStudy.contains(year, ignoreCase = true)
            val vOk = verified == null || att.verified == verified
            qOk && yOk && vOk
        }
        return ok(
            AttendeesResponse(
                meetingId = id,
                attendees = filtered,
                pagination = PaginationDto(
                    page = page,
                    limit = limit,
                    total = filtered.size,
                    hasMore = false
                )
            )
        )
    }

    override suspend fun updateArticleStatus(
        id: String,
        body: ArticleStatusRequest
    ): Response<ApiEnvelope<ArticleActionResponse>> {
        if (!isPreview()) return real.updateArticleStatus(id, body)
        val articles = sampleRecords["articles"]
        val idx = articles?.indexOfFirst { it.id == id } ?: -1
        if (idx >= 0 && articles != null) {
            articles[idx] = articles[idx].copy(status = body.status)
        }
        return ok(ArticleActionResponse(id = id, status = body.status))
    }

    override suspend fun trashArticle(id: String): Response<ApiEnvelope<ArticleActionResponse>> {
        if (!isPreview()) return real.trashArticle(id)
        sampleRecords["articles"]?.removeAll { it.id == id }
        return ok(ArticleActionResponse(id = id, trashed = true))
    }

    override suspend fun uploadMedia(file: MultipartBody.Part): Response<ApiEnvelope<MediaUploadResponse>> {
        if (!isPreview()) return real.uploadMedia(file)
        return ok(
            MediaUploadResponse(
                url = "https://esa-dekut.vercel.app/images/preview-placeholder.jpg",
                pathname = "preview/placeholder.jpg",
                mimeType = "image/jpeg",
                sizeBytes = 1024L
            )
        )
    }

    override suspend fun getAuditEvents(
        page: Int,
        limit: Int,
        actor: String?,
        action: String?
    ): Response<ApiEnvelope<AuditLogResponse>> {
        if (!isPreview()) return real.getAuditEvents(page, limit, actor, action)
        return ok(
            AuditLogResponse(
                events = sampleAuditEvents,
                pagination = PaginationDto(
                    page = page,
                    limit = limit,
                    total = sampleAuditEvents.size,
                    hasMore = false
                )
            )
        )
    }

    override suspend fun exportCsv(group: String, meetingId: String?): Response<ResponseBody> {
        if (!isPreview()) return real.exportCsv(group, meetingId)
        val csv = "id,title,status\npreview-1,DESA Preview Record ($group),Active\n"
        return Response.success(csv.toResponseBody("text/csv".toMediaType()))
    }
}
