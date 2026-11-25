package ke.ac.dkut.desa.admin.feature.content

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import ke.ac.dkut.desa.admin.core.database.ContentDraftDao
import ke.ac.dkut.desa.admin.core.database.ContentDraftEntity
import ke.ac.dkut.desa.admin.core.database.PendingMutationDao
import ke.ac.dkut.desa.admin.core.database.PendingMutationEntity
import ke.ac.dkut.desa.admin.core.database.SyncMutationWorker
import ke.ac.dkut.desa.admin.core.model.AdminRecordDto
import ke.ac.dkut.desa.admin.core.model.AppResult
import ke.ac.dkut.desa.admin.core.model.DesaErrorCode
import ke.ac.dkut.desa.admin.core.model.NairobiTimeUtils
import ke.ac.dkut.desa.admin.core.network.ApiCallExecutor
import ke.ac.dkut.desa.admin.core.network.ArticleStatusRequest
import ke.ac.dkut.desa.admin.core.network.DesaAdminApiService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.UUID
import javax.inject.Inject

enum class ContentTab(val label: String) {
    BLOG_REVIEW("Blog Review"),
    NEWS_EVENTS("News & Events"),
    GALLERY("Gallery")
}

data class NewsDraftState(
    val title: String = "",
    val type: String = "event",
    val eventDate: String = NairobiTimeUtils.currentDate(),
    val location: String = "DeKUT Main Campus, Nyeri",
    val excerpt: String = "",
    val content: String = "",
    val coverImageUrl: String = ""
)

data class GalleryDraftState(
    val title: String = "",
    val category: String = "Campus Events & Socials",
    val department: String = "School of Engineering",
    val location: String = "DeKUT Main Campus",
    val description: String = "",
    val preparedImage: PreparedImageUpload? = null,
    val uploadedImageUrl: String? = null
)

data class ContentUiState(
    val activeTab: ContentTab = ContentTab.BLOG_REVIEW,
    val isLoading: Boolean = true,
    val isSubmitting: Boolean = false,
    val articleSearch: String = "",
    val articleFilter: String = "Pending Review",
    val articles: List<AdminRecordDto> = emptyList(),
    val previewArticle: AdminRecordDto? = null,
    val newsDraft: NewsDraftState = NewsDraftState(),
    val galleryDraft: GalleryDraftState = GalleryDraftState(),
    val draftSavedLabel: String? = null,
    val errorMessage: String? = null,
    val statusMessage: String? = null
)

@HiltViewModel
class ContentViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val apiService: DesaAdminApiService,
    private val apiExecutor: ApiCallExecutor,
    private val contentDraftDao: ContentDraftDao,
    private val pendingMutationDao: PendingMutationDao
) : ViewModel() {

    private val _uiState = MutableStateFlow(ContentUiState())
    val uiState: StateFlow<ContentUiState> = _uiState.asStateFlow()

    init {
        restoreSavedDrafts()
        loadArticles()
    }

    private fun restoreSavedDrafts() {
        viewModelScope.launch {
            contentDraftDao.observeDraft(NEWS_DRAFT_ID).first()?.let { saved ->
                _uiState.update {
                    it.copy(
                        newsDraft = NewsDraftState(
                            title = saved.title,
                            type = saved.categoryOrType.ifBlank { "event" },
                            eventDate = saved.eventDate.ifBlank { NairobiTimeUtils.currentDate() },
                            location = saved.location.ifBlank { "DeKUT Main Campus, Nyeri" },
                            excerpt = saved.excerpt,
                            content = saved.contentOrDescription,
                            coverImageUrl = saved.uploadedImageUrl.orEmpty()
                        ),
                        draftSavedLabel = "Recovered News draft from local Room storage"
                    )
                }
            }
            contentDraftDao.observeDraft(GALLERY_DRAFT_ID).first()?.let { saved ->
                _uiState.update {
                    it.copy(
                        galleryDraft = it.galleryDraft.copy(
                            title = saved.title,
                            category = saved.categoryOrType.ifBlank { "Campus Events & Socials" },
                            department = saved.department.ifBlank { "School of Engineering" },
                            location = saved.location.ifBlank { "DeKUT Main Campus" },
                            description = saved.contentOrDescription,
                            uploadedImageUrl = saved.uploadedImageUrl
                        )
                    )
                }
            }
        }
    }

    fun selectTab(tab: ContentTab) {
        _uiState.update { it.copy(activeTab = tab, errorMessage = null, statusMessage = null) }
    }

    fun updateArticleFilter(search: String? = null, status: String? = null) {
        _uiState.update {
            it.copy(
                articleSearch = search ?: it.articleSearch,
                articleFilter = status ?: it.articleFilter
            )
        }
        loadArticles()
    }

    fun loadArticles() {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = it.articles.isEmpty(), errorMessage = null) }
            val res = apiExecutor.execute {
                apiService.getRecords(
                    group = "articles",
                    page = 0,
                    limit = 50,
                    query = state.articleSearch.ifBlank { null },
                    status = if (state.articleFilter == "All") null else state.articleFilter,
                    sort = "newest"
                )
            }
            when (res) {
                is AppResult.Success -> _uiState.update {
                    it.copy(isLoading = false, articles = res.data.items)
                }

                is AppResult.Failure -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = res.message)
                }
            }
        }
    }

    fun openArticlePreview(article: AdminRecordDto?) {
        _uiState.update { it.copy(previewArticle = article) }
    }

    fun updateArticleStatus(articleId: String, status: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null, statusMessage = null) }
            val res = apiExecutor.execute {
                apiService.updateArticleStatus(articleId, ArticleStatusRequest(status))
            }
            when (res) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            previewArticle = null,
                            statusMessage = "Article updated to '$status' and audited."
                        )
                    }
                    loadArticles()
                }

                is AppResult.Failure -> {
                    _uiState.update { it.copy(isSubmitting = false, errorMessage = res.message) }
                }
            }
        }
    }

    fun rejectAndTrashArticle(articleId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            when (val res = apiExecutor.execute { apiService.trashArticle(articleId) }) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            previewArticle = null,
                            statusMessage = "Article rejected and moved to Trash."
                        )
                    }
                    loadArticles()
                }

                is AppResult.Failure -> {
                    _uiState.update { it.copy(isSubmitting = false, errorMessage = res.message) }
                }
            }
        }
    }

    fun updateNewsDraft(transform: (NewsDraftState) -> NewsDraftState) {
        val next = transform(_uiState.value.newsDraft)
        _uiState.update {
            it.copy(
                newsDraft = next,
                draftSavedLabel = "Draft auto-saved locally",
                errorMessage = null
            )
        }
        viewModelScope.launch {
            contentDraftDao.saveDraft(
                ContentDraftEntity(
                    draftId = NEWS_DRAFT_ID,
                    draftType = "news",
                    title = next.title,
                    categoryOrType = next.type,
                    department = "",
                    location = next.location,
                    eventDate = next.eventDate,
                    excerpt = next.excerpt,
                    contentOrDescription = next.content,
                    localImageUri = null,
                    uploadedImageUrl = next.coverImageUrl.ifBlank { null },
                    updatedAtEpochMs = System.currentTimeMillis()
                )
            )
        }
    }

    fun uploadCoverForNews(uri: Uri) {
        uploadImageUri(uri) { uploadedUrl ->
            updateNewsDraft { it.copy(coverImageUrl = uploadedUrl) }
        }
    }

    fun publishNewsEvent() {
        val draft = _uiState.value.newsDraft
        val title = draft.title.trim()
        val content = draft.content.trim()
        if (title.isBlank() || title.length > 200 || content.isBlank() || content.length > 45000) {
            _uiState.update {
                it.copy(errorMessage = "Title (1–200 chars) and content (1–45,000 chars) are required.")
            }
            return
        }

        val payload = buildJsonObject {
            put("action", "createNews")
            put("title", title)
            put("type", draft.type)
            put("eventDate", draft.eventDate.trim())
            put("location", draft.location.trim().ifBlank { "DeKUT Main Campus, Nyeri" })
            put("excerpt", draft.excerpt.trim())
            put("content", content)
            if (draft.coverImageUrl.isNotBlank()) {
                put("coverImage", draft.coverImageUrl.trim())
            }
        }

        val idempotencyKey = UUID.randomUUID().toString()
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null, statusMessage = null) }
            when (val res = apiExecutor.execute { apiService.createRecord(idempotencyKey, payload) }) {
                is AppResult.Success -> {
                    contentDraftDao.deleteDraft(NEWS_DRAFT_ID)
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            newsDraft = NewsDraftState(),
                            draftSavedLabel = null,
                            statusMessage = "Published to DESA News & Events."
                        )
                    }
                }

                is AppResult.Failure -> {
                    if (res.code == DesaErrorCode.NETWORK_OFFLINE || res.code == DesaErrorCode.SERVICE_UNAVAILABLE) {
                        pendingMutationDao.enqueue(
                            PendingMutationEntity(
                                idempotencyKey = idempotencyKey,
                                operationType = "createNews",
                                payloadJson = payload.toString(),
                                status = "PENDING",
                                lastError = null,
                                createdAtEpochMs = System.currentTimeMillis(),
                                attemptCount = 0
                            )
                        )
                        SyncMutationWorker.enqueue(appContext)
                        _uiState.update {
                            it.copy(
                                isSubmitting = false,
                                statusMessage = "Offline: Queued for background sync (not published yet)."
                            )
                        }
                    } else {
                        _uiState.update { it.copy(isSubmitting = false, errorMessage = res.message) }
                    }
                }
            }
        }
    }

    fun updateGalleryDraft(transform: (GalleryDraftState) -> GalleryDraftState) {
        val next = transform(_uiState.value.galleryDraft)
        _uiState.update { it.copy(galleryDraft = next, errorMessage = null) }
        viewModelScope.launch {
            contentDraftDao.saveDraft(
                ContentDraftEntity(
                    draftId = GALLERY_DRAFT_ID,
                    draftType = "gallery",
                    title = next.title,
                    categoryOrType = next.category,
                    department = next.department,
                    location = next.location,
                    eventDate = "",
                    excerpt = "",
                    contentOrDescription = next.description,
                    localImageUri = null,
                    uploadedImageUrl = next.uploadedImageUrl,
                    updatedAtEpochMs = System.currentTimeMillis()
                )
            )
        }
    }

    fun selectGalleryImage(uri: Uri) {
        viewModelScope.launch {
            when (val validation = ImageUploadValidator.readAndCompressIfNeeded(appContext, uri)) {
                is ImageValidationResult.Invalid -> {
                    _uiState.update { it.copy(errorMessage = validation.reason) }
                }

                is ImageValidationResult.Valid -> {
                    updateGalleryDraft {
                        it.copy(preparedImage = validation.prepared, uploadedImageUrl = null)
                    }
                }
            }
        }
    }

    fun clearSelectedGalleryImage() {
        updateGalleryDraft { it.copy(preparedImage = null, uploadedImageUrl = null) }
    }

    fun uploadAndPublishGalleryPhoto() {
        val draft = _uiState.value.galleryDraft
        if (draft.title.trim().isBlank()) {
            _uiState.update { it.copy(errorMessage = "Photo title is required.") }
            return
        }
        if (draft.preparedImage == null && draft.uploadedImageUrl.isNullOrBlank()) {
            _uiState.update { it.copy(errorMessage = "Select a WebP, JPEG, or PNG image under 4.5 MB.") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null, statusMessage = null) }
            var finalImageUrl = draft.uploadedImageUrl

            if (finalImageUrl.isNullOrBlank() && draft.preparedImage != null) {
                val prepared = draft.preparedImage
                val part = MultipartBody.Part.createFormData(
                    "file",
                    prepared.fileName,
                    prepared.bytes.toRequestBody(prepared.mimeType.toMediaType())
                )
                when (val uploadRes = apiExecutor.execute { apiService.uploadMedia(part) }) {
                    is AppResult.Success -> {
                        finalImageUrl = uploadRes.data.url
                        updateGalleryDraft { it.copy(uploadedImageUrl = finalImageUrl) }
                    }

                    is AppResult.Failure -> {
                        _uiState.update {
                            it.copy(isSubmitting = false, errorMessage = uploadRes.message)
                        }
                        return@launch
                    }
                }
            }

            val payload = buildJsonObject {
                put("action", "createGalleryPhoto")
                put("title", draft.title.trim())
                put("image", finalImageUrl!!)
                put("category", draft.category.trim())
                put("department", draft.department.trim())
                put("location", draft.location.trim())
                put("description", draft.description.trim())
            }

            val idempotencyKey = UUID.randomUUID().toString()
            when (val saveRes = apiExecutor.execute { apiService.createRecord(idempotencyKey, payload) }) {
                is AppResult.Success -> {
                    contentDraftDao.deleteDraft(GALLERY_DRAFT_ID)
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            galleryDraft = GalleryDraftState(),
                            statusMessage = "Gallery photo published."
                        )
                    }
                }

                is AppResult.Failure -> {
                    _uiState.update { it.copy(isSubmitting = false, errorMessage = saveRes.message) }
                }
            }
        }
    }

    private fun uploadImageUri(uri: Uri, onUploaded: (String) -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            when (val validation = ImageUploadValidator.readAndCompressIfNeeded(appContext, uri)) {
                is ImageValidationResult.Invalid -> {
                    _uiState.update { it.copy(isSubmitting = false, errorMessage = validation.reason) }
                }

                is ImageValidationResult.Valid -> {
                    val prepared = validation.prepared
                    val part = MultipartBody.Part.createFormData(
                        "file",
                        prepared.fileName,
                        prepared.bytes.toRequestBody(prepared.mimeType.toMediaType())
                    )
                    when (val uploadRes = apiExecutor.execute { apiService.uploadMedia(part) }) {
                        is AppResult.Success -> {
                            _uiState.update {
                                it.copy(
                                    isSubmitting = false,
                                    statusMessage = "Image uploaded (${prepared.sizeBytes / 1024} KB)."
                                )
                            }
                            onUploaded(uploadRes.data.url)
                        }

                        is AppResult.Failure -> {
                            _uiState.update {
                                it.copy(isSubmitting = false, errorMessage = uploadRes.message)
                            }
                        }
                    }
                }
            }
        }
    }

    companion object {
        private const val NEWS_DRAFT_ID = "news-active-draft"
        private const val GALLERY_DRAFT_ID = "gallery-active-draft"

        fun field(record: AdminRecordDto, key: String): String =
            runCatching { record.fields[key]?.jsonPrimitive?.content }.getOrNull().orEmpty()
    }
}
