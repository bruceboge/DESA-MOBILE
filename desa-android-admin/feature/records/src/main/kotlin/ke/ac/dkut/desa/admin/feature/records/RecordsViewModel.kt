package ke.ac.dkut.desa.admin.feature.records

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ke.ac.dkut.desa.admin.core.database.CachedRecordDao
import ke.ac.dkut.desa.admin.core.database.CachedRecordEntity
import ke.ac.dkut.desa.admin.core.model.AdminRecordDto
import ke.ac.dkut.desa.admin.core.model.AppResult
import ke.ac.dkut.desa.admin.core.model.DesaErrorCode
import ke.ac.dkut.desa.admin.core.network.ApiCallExecutor
import ke.ac.dkut.desa.admin.core.network.DesaAdminApiService
import ke.ac.dkut.desa.admin.core.network.PatchRecordRequest
import ke.ac.dkut.desa.admin.core.network.TrashRecordRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import javax.inject.Inject

enum class RecordGroupOption(val wire: String, val label: String) {
    MEMBERS("members", "Members"),
    REGISTRATIONS("registrations", "Registrations"),
    CONTACTS("contacts", "Contacts"),
    GALA("gala", "Gala"),
    ATTENDANCE("attendance", "Attendance"),
    NEWS("news", "News & Events"),
    GALLERY("gallery", "Gallery"),
    ARTICLES("articles", "Articles"),
    MEETINGS("meetings", "Meetings"),
    TRASH("trash", "Trash")
}

data class RecordsUiState(
    val group: RecordGroupOption = RecordGroupOption.MEMBERS,
    val searchQuery: String = "",
    val statusFilter: String = "",
    val departmentFilter: String = "",
    val sort: String = "newest",
    val page: Int = 0,
    val total: Int = 0,
    val hasMore: Boolean = false,
    val isLoading: Boolean = true,
    val isMutating: Boolean = false,
    val isOffline: Boolean = false,
    val records: List<AdminRecordDto> = emptyList(),
    val selectedRecord: AdminRecordDto? = null,
    val conflictMessage: String? = null,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
    val exportedCsvPreview: String? = null
)

@HiltViewModel
class RecordsViewModel @Inject constructor(
    private val apiService: DesaAdminApiService,
    private val apiExecutor: ApiCallExecutor,
    private val cachedRecordDao: CachedRecordDao,
    private val json: Json
) : ViewModel() {

    private val _uiState = MutableStateFlow(RecordsUiState())
    val uiState: StateFlow<RecordsUiState> = _uiState.asStateFlow()

    init {
        loadPage(resetPage = true)
    }

    fun selectGroup(group: RecordGroupOption) {
        if (_uiState.value.group == group) return
        _uiState.update {
            it.copy(
                group = group,
                page = 0,
                statusFilter = "",
                departmentFilter = "",
                selectedRecord = null
            )
        }
        loadPage(resetPage = true)
    }

    fun updateSearch(query: String) {
        _uiState.update { it.copy(searchQuery = query, page = 0) }
        loadPage(resetPage = true)
    }

    fun updateSort(sort: String) {
        _uiState.update { it.copy(sort = sort, page = 0) }
        loadPage(resetPage = true)
    }

    fun loadNextPage() {
        val current = _uiState.value
        if (!current.hasMore || current.isLoading) return
        _uiState.update { it.copy(page = it.page + 1) }
        loadPage(resetPage = false)
    }

    fun loadPage(resetPage: Boolean = true) {
        val state = _uiState.value
        val targetPage = if (resetPage) 0 else state.page
        viewModelScope.launch {
            _uiState.update {
                it.copy(isLoading = resetPage && it.records.isEmpty(), errorMessage = null)
            }

            val res = apiExecutor.execute {
                apiService.getRecords(
                    group = state.group.wire,
                    page = targetPage,
                    limit = 25,
                    query = state.searchQuery.ifBlank { null },
                    status = state.statusFilter.ifBlank { null },
                    department = state.departmentFilter.ifBlank { null },
                    sort = state.sort
                )
            }

            when (res) {
                is AppResult.Success -> {
                    val now = System.currentTimeMillis()
                    if (resetPage) {
                        cachedRecordDao.clearGroup(state.group.wire)
                    }
                    cachedRecordDao.upsertAll(
                        res.data.items.map { item ->
                            CachedRecordEntity(
                                id = item.id,
                                recordGroup = state.group.wire,
                                recordType = item.recordType,
                                summaryTitle = item.summaryTitle,
                                summarySubtitle = item.summarySubtitle,
                                status = item.status,
                                updatedAt = item.updatedAt,
                                createdAt = item.createdAt,
                                trashedAt = item.trashedAt,
                                fieldsJson = item.fields.toString(),
                                cachedAtEpochMs = now
                            )
                        }
                    )
                    val combined = if (resetPage) {
                        res.data.items
                    } else {
                        (_uiState.value.records + res.data.items).distinctBy { it.id }
                    }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isOffline = false,
                            page = res.data.pagination.page,
                            total = res.data.pagination.total,
                            hasMore = res.data.pagination.hasMore,
                            records = combined
                        )
                    }
                }

                is AppResult.Failure -> {
                    val cached = cachedRecordDao.observeGroup(state.group.wire).first().map { entity ->
                        val parsedFields = runCatching {
                            json.decodeFromString(JsonObject.serializer(), entity.fieldsJson)
                        }.getOrDefault(buildJsonObject {})
                        AdminRecordDto(
                            id = entity.id,
                            recordType = entity.recordType,
                            createdAt = entity.createdAt,
                            updatedAt = entity.updatedAt,
                            trashedAt = entity.trashedAt,
                            summaryTitle = entity.summaryTitle,
                            summarySubtitle = entity.summarySubtitle,
                            status = entity.status,
                            fields = parsedFields
                        )
                    }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isOffline = res.code == DesaErrorCode.NETWORK_OFFLINE,
                            records = if (cached.isNotEmpty()) cached else it.records,
                            errorMessage = res.message
                        )
                    }
                }
            }
        }
    }

    fun selectRecord(record: AdminRecordDto?) {
        _uiState.update { it.copy(selectedRecord = record) }
    }

    fun updateMemberOrPaymentFields(
        record: AdminRecordDto,
        membershipStatus: String?,
        paymentStatus: String?,
        department: String?,
        yearOfStudy: String?,
        galaPaymentStatus: String?,
        galaMpesaRef: String?,
        contactStatus: String?
    ) {
        val updates = buildJsonObject {
            when (record.recordType) {
                "membership", "registration" -> {
                    membershipStatus?.let { put("membershipStatus", it) }
                    paymentStatus?.let { put("paymentStatus", it) }
                    department?.let { put("department", it) }
                    yearOfStudy?.let { put("yearOfStudy", it) }
                }

                "gala" -> {
                    galaPaymentStatus?.let { put("paymentStatus", it) }
                    galaMpesaRef?.let { put("mpesaRef", it) }
                }

                "contact" -> {
                    contactStatus?.let { put("status", it) }
                }
            }
        }
        if (updates.isEmpty()) return

        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null, statusMessage = null) }
            val res = apiExecutor.execute {
                apiService.updateRecord(
                    id = record.id,
                    body = PatchRecordRequest(
                        recordType = record.recordType,
                        updates = updates,
                        expectedUpdatedAt = record.updatedAt
                    )
                )
            }
            when (res) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isMutating = false,
                            selectedRecord = res.data.record,
                            statusMessage = "Record updated and audited."
                        )
                    }
                    loadPage(resetPage = true)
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

    fun executeTrashAction(record: AdminRecordDto, action: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null, statusMessage = null) }
            val res = apiExecutor.execute {
                apiService.trashOrDeleteRecord(
                    id = record.id,
                    body = TrashRecordRequest(recordType = record.recordType, action = action)
                )
            }
            when (res) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isMutating = false,
                            selectedRecord = null,
                            statusMessage = when (action) {
                                "restore" -> "Record restored."
                                "permanentDelete" -> "Record permanently deleted."
                                else -> "Moved to Trash."
                            }
                        )
                    }
                    loadPage(resetPage = true)
                }

                is AppResult.Failure -> {
                    _uiState.update { it.copy(isMutating = false, errorMessage = res.message) }
                }
            }
        }
    }

    fun exportGroupCsv() {
        val group = _uiState.value.group
        if (group == RecordGroupOption.TRASH ||
            group !in setOf(
                RecordGroupOption.MEMBERS,
                RecordGroupOption.CONTACTS,
                RecordGroupOption.GALA,
                RecordGroupOption.ATTENDANCE,
                RecordGroupOption.MEETINGS
            )
        ) {
            _uiState.update {
                it.copy(errorMessage = "CSV export is available for Members, Contacts, Gala, Attendance, and Meetings.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null) }
            try {
                val res = apiService.exportCsv(group = group.wire)
                if (res.isSuccessful) {
                    _uiState.update {
                        it.copy(
                            isMutating = false,
                            exportedCsvPreview = res.body()?.string().orEmpty()
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(isMutating = false, errorMessage = "Export denied (HTTP ${res.code()}).")
                    }
                }
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(isMutating = false, errorMessage = "Export requires server connection.")
                }
            }
        }
    }

    fun dismissCsvPreview() {
        _uiState.update { it.copy(exportedCsvPreview = null) }
    }

    fun dismissConflict() {
        _uiState.update { it.copy(conflictMessage = null, selectedRecord = null) }
        loadPage(resetPage = true)
    }

    companion object {
        fun fieldString(record: AdminRecordDto, key: String): String =
            runCatching { record.fields[key]?.jsonPrimitive?.content }.getOrNull().orEmpty()
    }
}
