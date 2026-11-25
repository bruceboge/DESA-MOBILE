package ke.ac.dkut.desa.admin.feature.meetings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ke.ac.dkut.desa.admin.core.database.CachedMeetingDao
import ke.ac.dkut.desa.admin.core.database.CachedMeetingEntity
import ke.ac.dkut.desa.admin.core.database.DesaPreferences
import ke.ac.dkut.desa.admin.core.model.AppResult
import ke.ac.dkut.desa.admin.core.model.AttendanceRecordDto
import ke.ac.dkut.desa.admin.core.model.DesaErrorCode
import ke.ac.dkut.desa.admin.core.model.MeetingDto
import ke.ac.dkut.desa.admin.core.model.NairobiTimeUtils
import ke.ac.dkut.desa.admin.core.network.ApiCallExecutor
import ke.ac.dkut.desa.admin.core.network.CreateMeetingRequest
import ke.ac.dkut.desa.admin.core.network.DesaAdminApiService
import ke.ac.dkut.desa.admin.core.network.PatchMeetingRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.UUID
import javax.inject.Inject

data class MeetingEditorState(
    val editingMeetingId: String? = null,
    val expectedUpdatedAt: String? = null,
    val title: String = "",
    val sessionDate: String = NairobiTimeUtils.currentDate(),
    val opensAt: String = "14:00",
    val closesAt: String = "17:00",
    val location: String = "DeKUT Main Campus",
    val description: String = "",
    val status: String = "Open"
)

data class MeetingsUiState(
    val isLoading: Boolean = true,
    val isMutating: Boolean = false,
    val isOffline: Boolean = false,
    val nairobiDate: String = NairobiTimeUtils.currentDate(),
    val nairobiTime: String = NairobiTimeUtils.currentTime(),
    val meetings: List<MeetingDto> = emptyList(),
    val selectedMeeting: MeetingDto? = null,
    val attendees: List<AttendanceRecordDto> = emptyList(),
    val attendeeTotal: Int = 0,
    val attendeeSearch: String = "",
    val attendeeYearFilter: String = "",
    val attendeeVerifiedOnly: Boolean? = null,
    val editor: MeetingEditorState? = null,
    val conflictMessage: String? = null,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
    val exportedCsvPreview: String? = null
)

@HiltViewModel
class MeetingsViewModel @Inject constructor(
    private val apiService: DesaAdminApiService,
    private val apiExecutor: ApiCallExecutor,
    private val cachedMeetingDao: CachedMeetingDao,
    private val preferences: DesaPreferences
) : ViewModel() {

    private val _uiState = MutableStateFlow(MeetingsUiState())
    val uiState: StateFlow<MeetingsUiState> = _uiState.asStateFlow()

    init {
        loadMeetings()
    }

    fun loadMeetings() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = it.meetings.isEmpty(), errorMessage = null) }
            when (val res = apiExecutor.execute { apiService.getMeetings() }) {
                is AppResult.Success -> {
                    val nowMs = System.currentTimeMillis()
                    preferences.updateLastSynced(nowMs)
                    cachedMeetingDao.clearAll()
                    cachedMeetingDao.upsertAll(
                        res.data.meetings.map {
                            CachedMeetingEntity(
                                id = it.id,
                                title = it.title,
                                sessionDate = it.sessionDate,
                                opensAt = it.opensAt,
                                closesAt = it.closesAt,
                                location = it.location,
                                description = it.description,
                                status = it.status,
                                effectiveState = it.effectiveState,
                                createdAt = it.createdAt,
                                updatedAt = it.updatedAt,
                                cachedAtEpochMs = nowMs
                            )
                        }
                    )
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isOffline = false,
                            nairobiDate = res.data.nairobiDate,
                            nairobiTime = res.data.nairobiTime,
                            meetings = res.data.meetings
                        )
                    }
                }

                is AppResult.Failure -> {
                    val cached = cachedMeetingDao.observeAll().first().map {
                        MeetingDto(
                            id = it.id,
                            title = it.title,
                            sessionDate = it.sessionDate,
                            opensAt = it.opensAt,
                            closesAt = it.closesAt,
                            location = it.location,
                            description = it.description,
                            status = it.status,
                            effectiveState = NairobiTimeUtils.computeEffectiveState(
                                it.status,
                                it.sessionDate,
                                it.opensAt,
                                it.closesAt
                            ),
                            createdAt = it.createdAt,
                            updatedAt = it.updatedAt
                        )
                    }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isOffline = res.code == DesaErrorCode.NETWORK_OFFLINE,
                            meetings = if (cached.isNotEmpty()) cached else it.meetings,
                            errorMessage = res.message
                        )
                    }
                }
            }
        }
    }

    fun openCreateDialog() {
        _uiState.update { it.copy(editor = MeetingEditorState(), errorMessage = null) }
    }

    fun openEditDialog(meeting: MeetingDto) {
        _uiState.update {
            it.copy(
                editor = MeetingEditorState(
                    editingMeetingId = meeting.id,
                    expectedUpdatedAt = meeting.updatedAt,
                    title = meeting.title,
                    sessionDate = meeting.sessionDate,
                    opensAt = meeting.opensAt,
                    closesAt = meeting.closesAt,
                    location = meeting.location,
                    description = meeting.description,
                    status = meeting.status
                ),
                errorMessage = null
            )
        }
    }

    fun updateEditor(transform: (MeetingEditorState) -> MeetingEditorState) {
        _uiState.update { current ->
            val ed = current.editor ?: return@update current
            current.copy(editor = transform(ed))
        }
    }

    fun dismissEditor() {
        _uiState.update { it.copy(editor = null) }
    }

    fun saveMeeting() {
        val editor = _uiState.value.editor ?: return
        val title = editor.title.trim()
        if (title.isBlank() || title.length > 200) {
            _uiState.update { it.copy(errorMessage = "Meeting title must be 1 to 200 characters.") }
            return
        }
        if (!NairobiTimeUtils.isMeetingDateTodayOrFuture(editor.sessionDate)) {
            _uiState.update {
                it.copy(errorMessage = "Meeting date must be today or future in Africa/Nairobi.")
            }
            return
        }
        if (!NairobiTimeUtils.isClosingAfterOpening(editor.opensAt, editor.closesAt)) {
            _uiState.update {
                it.copy(errorMessage = "Closing time must be later than opening time (HH:mm EAT).")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null, statusMessage = null) }
            val result = if (editor.editingMeetingId == null) {
                val idempotencyKey = UUID.randomUUID().toString()
                apiExecutor.execute {
                    apiService.createMeeting(
                        idempotencyKey = idempotencyKey,
                        body = CreateMeetingRequest(
                            title = title,
                            sessionDate = editor.sessionDate,
                            opensAt = editor.opensAt,
                            closesAt = editor.closesAt,
                            location = editor.location.trim().ifBlank { "DeKUT Main Campus" },
                            description = editor.description.trim(),
                            status = editor.status
                        )
                    )
                }
            } else {
                val patch = buildJsonObject {
                    put("title", title)
                    put("sessionDate", editor.sessionDate)
                    put("opensAt", editor.opensAt)
                    put("closesAt", editor.closesAt)
                    put("location", editor.location.trim().ifBlank { "DeKUT Main Campus" })
                    put("description", editor.description.trim())
                    put("status", editor.status)
                }
                apiExecutor.execute {
                    apiService.updateMeeting(
                        id = editor.editingMeetingId,
                        body = PatchMeetingRequest(
                            updates = patch,
                            expectedUpdatedAt = editor.expectedUpdatedAt
                        )
                    )
                }
            }

            when (result) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isMutating = false,
                            editor = null,
                            statusMessage = "Meeting saved and audited on DESA server."
                        )
                    }
                    loadMeetings()
                }

                is AppResult.Failure -> {
                    if (result.code == DesaErrorCode.CONFLICT) {
                        _uiState.update {
                            it.copy(isMutating = false, conflictMessage = result.message)
                        }
                    } else {
                        _uiState.update { it.copy(isMutating = false, errorMessage = result.message) }
                    }
                }
            }
        }
    }

    fun updateMeetingStatus(meeting: MeetingDto, newStatus: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null, statusMessage = null) }
            val patch = buildJsonObject { put("status", newStatus) }
            when (
                val res = apiExecutor.execute {
                    apiService.updateMeeting(
                        id = meeting.id,
                        body = PatchMeetingRequest(
                            updates = patch,
                            expectedUpdatedAt = meeting.updatedAt
                        )
                    )
                }
            ) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isMutating = false,
                            statusMessage = "Meeting marked $newStatus."
                        )
                    }
                    loadMeetings()
                }

                is AppResult.Failure -> {
                    if (res.code == DesaErrorCode.CONFLICT) {
                        _uiState.update { it.copy(isMutating = false, conflictMessage = res.message) }
                    } else {
                        _uiState.update { it.copy(isMutating = false, errorMessage = res.message) }
                    }
                }
            }
        }
    }

    fun trashMeeting(meetingId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null) }
            when (val res = apiExecutor.execute { apiService.trashMeeting(meetingId) }) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isMutating = false,
                            selectedMeeting = null,
                            statusMessage = "Meeting moved to Trash."
                        )
                    }
                    loadMeetings()
                }

                is AppResult.Failure -> {
                    _uiState.update { it.copy(isMutating = false, errorMessage = res.message) }
                }
            }
        }
    }

    fun selectMeetingForAttendees(meeting: MeetingDto) {
        _uiState.update {
            it.copy(
                selectedMeeting = meeting,
                attendeeSearch = "",
                attendeeYearFilter = "",
                attendeeVerifiedOnly = null
            )
        }
        loadAttendees(meeting.id)
    }

    fun clearSelectedMeeting() {
        _uiState.update { it.copy(selectedMeeting = null, attendees = emptyList()) }
    }

    fun updateAttendeeFilters(
        search: String? = null,
        year: String? = null,
        verifiedOnly: Boolean? = _uiState.value.attendeeVerifiedOnly
    ) {
        val selected = _uiState.value.selectedMeeting ?: return
        _uiState.update {
            it.copy(
                attendeeSearch = search ?: it.attendeeSearch,
                attendeeYearFilter = year ?: it.attendeeYearFilter,
                attendeeVerifiedOnly = verifiedOnly
            )
        }
        loadAttendees(selected.id)
    }

    private fun loadAttendees(meetingId: String) {
        val state = _uiState.value
        viewModelScope.launch {
            val res = apiExecutor.execute {
                apiService.getMeetingAttendees(
                    id = meetingId,
                    query = state.attendeeSearch.ifBlank { null },
                    year = state.attendeeYearFilter.ifBlank { null },
                    verified = state.attendeeVerifiedOnly
                )
            }
            when (res) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            attendees = res.data.attendees,
                            attendeeTotal = res.data.pagination.total
                        )
                    }
                }

                is AppResult.Failure -> {
                    _uiState.update { it.copy(errorMessage = res.message) }
                }
            }
        }
    }

    fun exportAttendanceCsv(meetingId: String?) {
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null) }
            try {
                val res = apiService.exportCsv(group = "attendance", meetingId = meetingId)
                if (res.isSuccessful) {
                    val csv = res.body()?.string().orEmpty()
                    _uiState.update {
                        it.copy(
                            isMutating = false,
                            exportedCsvPreview = csv,
                            statusMessage = "Audited CSV export ready."
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(isMutating = false, errorMessage = "Export failed (HTTP ${res.code()}).")
                    }
                }
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(isMutating = false, errorMessage = "Could not export attendance CSV while offline.")
                }
            }
        }
    }

    fun dismissCsvPreview() {
        _uiState.update { it.copy(exportedCsvPreview = null) }
    }

    fun dismissConflict() {
        _uiState.update { it.copy(conflictMessage = null, editor = null) }
        loadMeetings()
    }
}
