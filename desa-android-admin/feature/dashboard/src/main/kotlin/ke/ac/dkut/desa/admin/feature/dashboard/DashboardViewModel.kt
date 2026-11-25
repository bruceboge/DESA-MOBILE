package ke.ac.dkut.desa.admin.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ke.ac.dkut.desa.admin.core.database.DesaPreferences
import ke.ac.dkut.desa.admin.core.database.PendingMutationDao
import ke.ac.dkut.desa.admin.core.model.AppResult
import ke.ac.dkut.desa.admin.core.model.DesaErrorCode
import ke.ac.dkut.desa.admin.core.model.MobileOverviewDto
import ke.ac.dkut.desa.admin.core.network.ApiCallExecutor
import ke.ac.dkut.desa.admin.core.network.DesaAdminApiService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

data class DashboardUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isOffline: Boolean = false,
    val lastSyncedLabel: String = "Never",
    val overview: MobileOverviewDto? = null,
    val pendingQueueCount: Int = 0,
    val errorMessage: String? = null
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val apiService: DesaAdminApiService,
    private val apiExecutor: ApiCallExecutor,
    private val preferences: DesaPreferences,
    private val pendingMutationDao: PendingMutationDao
) : ViewModel() {

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    init {
        observeLocalMetadata()
        refresh(initial = true)
    }

    private fun observeLocalMetadata() {
        viewModelScope.launch {
            preferences.state.collect { prefs ->
                _uiState.update {
                    it.copy(lastSyncedLabel = formatSyncTimestamp(prefs.lastSyncedEpochMs))
                }
            }
        }
        viewModelScope.launch {
            pendingMutationDao.observeAll().collect { pending ->
                _uiState.update { it.copy(pendingQueueCount = pending.size) }
            }
        }
    }

    fun refresh(initial: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = initial && it.overview == null,
                    isRefreshing = !initial,
                    errorMessage = null
                )
            }

            when (val res = apiExecutor.execute { apiService.getOverview() }) {
                is AppResult.Success -> {
                    preferences.updateLastSynced()
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            isOffline = false,
                            overview = res.data,
                            errorMessage = null
                        )
                    }
                }

                is AppResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            isOffline = res.code == DesaErrorCode.NETWORK_OFFLINE,
                            errorMessage = res.message
                        )
                    }
                }
            }
        }
    }

    private fun formatSyncTimestamp(epochMs: Long): String {
        if (epochMs <= 0L) return "Not synced yet"
        val formatter = DateTimeFormatter.ofPattern("dd MMM HH:mm 'EAT'")
            .withZone(ZoneId.of("Africa/Nairobi"))
        return formatter.format(Instant.ofEpochMilli(epochMs))
    }
}
