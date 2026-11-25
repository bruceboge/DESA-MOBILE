package ke.ac.dkut.desa.admin.feature.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import ke.ac.dkut.desa.admin.core.auth.AuthEvent
import ke.ac.dkut.desa.admin.core.auth.AuthEventBus
import ke.ac.dkut.desa.admin.core.auth.BiometricHelper
import ke.ac.dkut.desa.admin.core.auth.TokenStore
import ke.ac.dkut.desa.admin.core.database.DesaDatabase
import ke.ac.dkut.desa.admin.core.database.DesaPreferences
import ke.ac.dkut.desa.admin.core.model.AppResult
import ke.ac.dkut.desa.admin.core.model.AuditActivityDto
import ke.ac.dkut.desa.admin.core.model.SessionInfoResponse
import ke.ac.dkut.desa.admin.core.network.ApiCallExecutor
import ke.ac.dkut.desa.admin.core.network.DesaAdminApiService
import ke.ac.dkut.desa.admin.core.network.LogoutRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val adminEmail: String = "",
    val sessionInfo: SessionInfoResponse? = null,
    val biometricSupported: Boolean = false,
    val biometricEnabled: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val auditEvents: List<AuditActivityDto> = emptyList(),
    val isLoading: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val apiService: DesaAdminApiService,
    private val apiExecutor: ApiCallExecutor,
    private val tokenStore: TokenStore,
    private val authEventBus: AuthEventBus,
    private val database: DesaDatabase,
    private val preferences: DesaPreferences,
    private val biometricHelper: BiometricHelper
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        SettingsUiState(
            adminEmail = tokenStore.getAdminProfile()?.email.orEmpty(),
            biometricSupported = biometricHelper.isBiometricAvailable(context)
        )
    )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            preferences.state.collect { prefs ->
                _uiState.update {
                    it.copy(
                        biometricEnabled = prefs.biometricEnabled,
                        notificationsEnabled = prefs.notificationsEnabled
                    )
                }
            }
        }
        loadSessionAndAudit()
    }

    fun loadSessionAndAudit() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val sessionRes = apiExecutor.execute { apiService.getSession() }
            val auditRes = apiExecutor.execute { apiService.getAuditEvents(page = 0, limit = 15) }

            _uiState.update { current ->
                current.copy(
                    isLoading = false,
                    sessionInfo = (sessionRes as? AppResult.Success)?.data ?: current.sessionInfo,
                    auditEvents = (auditRes as? AppResult.Success)?.data?.events ?: current.auditEvents,
                    errorMessage = (sessionRes as? AppResult.Failure)?.message
                )
            }
        }
    }

    fun toggleBiometric(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setBiometricEnabled(enabled)
        }
    }

    fun toggleNotifications(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setNotificationsEnabled(enabled)
        }
    }

    fun clearLocalCache() {
        viewModelScope.launch {
            database.purgeAllSensitiveCache()
            _uiState.update {
                it.copy(statusMessage = "Cleared local record cache, drafts, and sync queue.")
            }
        }
    }

    fun logout(allDevices: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching { apiService.logout(LogoutRequest(allDevices = allDevices)) }
            tokenStore.clear()
            database.purgeAllSensitiveCache()
            preferences.clearOnLogout()
            _uiState.update { it.copy(isLoading = false) }
            authEventBus.emit(AuthEvent.LoggedOut)
        }
    }
}
