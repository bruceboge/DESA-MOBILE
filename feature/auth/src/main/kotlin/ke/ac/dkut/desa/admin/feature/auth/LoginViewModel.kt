package ke.ac.dkut.desa.admin.feature.auth

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ke.ac.dkut.desa.admin.core.auth.PreviewSessionConstants
import ke.ac.dkut.desa.admin.core.auth.TokenStore
import ke.ac.dkut.desa.admin.core.database.DesaPreferences
import ke.ac.dkut.desa.admin.core.model.AdminProfile
import ke.ac.dkut.desa.admin.core.model.AppResult
import ke.ac.dkut.desa.admin.core.model.DesaErrorCode
import ke.ac.dkut.desa.admin.core.model.TokenPairDto
import ke.ac.dkut.desa.admin.core.network.ApiCallExecutor
import ke.ac.dkut.desa.admin.core.network.DesaAdminApiService
import ke.ac.dkut.desa.admin.core.network.LoginRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LoginUiState(
    val email: String = "",
    val password: String = "",
    val passwordVisible: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val isOfflineError: Boolean = false,
    val canOfferBiometricUnlock: Boolean = false,
    val activeSessionEmail: String? = null,
    val sessionExpiredNotice: String? = null
)

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val apiService: DesaAdminApiService,
    private val apiExecutor: ApiCallExecutor,
    private val tokenStore: TokenStore,
    private val preferences: DesaPreferences
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    init {
        refreshStoredSessionBanner()
    }

    fun refreshStoredSessionBanner(expiredNotice: String? = null) {
        viewModelScope.launch {
            val prefs = preferences.state.first()
            val stored = tokenStore.readSession()
            _uiState.update {
                it.copy(
                    canOfferBiometricUnlock = prefs.biometricEnabled && stored != null,
                    activeSessionEmail = stored?.adminEmail,
                    sessionExpiredNotice = expiredNotice ?: it.sessionExpiredNotice
                )
            }
        }
    }

    fun onEmailChange(value: String) {
        _uiState.update { it.copy(email = value, errorMessage = null, isOfflineError = false) }
    }

    fun onPasswordChange(value: String) {
        _uiState.update { it.copy(password = value, errorMessage = null, isOfflineError = false) }
    }

    fun togglePasswordVisibility() {
        _uiState.update { it.copy(passwordVisible = !it.passwordVisible) }
    }

    fun signIn(onAuthenticated: () -> Unit) {
        val current = _uiState.value
        val email = current.email.trim().lowercase()
        val password = current.password

        if (!email.contains("@") || email.length > 254 || password.isBlank()) {
            _uiState.update {
                it.copy(errorMessage = "Enter your authorized DESA administrator email and password.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    isOfflineError = false,
                    sessionExpiredNotice = null
                )
            }

            val deviceLabel = "${Build.MANUFACTURER} ${Build.MODEL}".take(80)
            val result = apiExecutor.execute {
                apiService.login(
                    LoginRequest(
                        email = email,
                        password = password,
                        deviceLabel = deviceLabel
                    )
                )
            }

            when (result) {
                is AppResult.Success -> {
                    tokenStore.saveTokenPair(result.data)
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            password = "",
                            errorMessage = null,
                            activeSessionEmail = result.data.admin.email
                        )
                    }
                    onAuthenticated()
                }

                is AppResult.Failure -> {
                    val message = when (result.code) {
                        DesaErrorCode.RATE_LIMITED -> {
                            val retry = result.retryAfterSeconds ?: 60L
                            "Too many attempts. Please wait $retry seconds before trying again."
                        }

                        DesaErrorCode.NETWORK_OFFLINE -> {
                            "Offline: Connect to the internet to verify administrator credentials."
                        }

                        else -> result.message
                    }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = message,
                            isOfflineError = result.code == DesaErrorCode.NETWORK_OFFLINE
                        )
                    }
                }
            }
        }
    }

    fun enterPreviewMode(onAuthenticated: () -> Unit) {
        val previewTokenPair = TokenPairDto(
            accessToken = PreviewSessionConstants.PREVIEW_ACCESS_TOKEN,
            refreshToken = "desa-ui-preview-refresh",
            expiresInSeconds = 3600L,
            idleTimeoutSeconds = 3600L,
            absoluteExpiresAt = "2099-12-31T23:59:59Z",
            admin = AdminProfile(
                userId = "preview-admin",
                email = "secretariat.preview@dkut.ac.ke"
            )
        )
        tokenStore.saveTokenPair(previewTokenPair)
        _uiState.update {
            it.copy(
                isLoading = false,
                errorMessage = null,
                sessionExpiredNotice = null,
                activeSessionEmail = previewTokenPair.admin.email
            )
        }
        onAuthenticated()
    }

    fun verifyActiveSessionForBiometric(
        onVerified: () -> Unit,
        onInvalidSession: () -> Unit
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val res = apiExecutor.execute { apiService.getSession() }) {
                is AppResult.Success -> {
                    tokenStore.touchActivity()
                    _uiState.update { it.copy(isLoading = false) }
                    onVerified()
                }

                is AppResult.Failure -> {
                    if (res.code == DesaErrorCode.UNAUTHORIZED || res.code == DesaErrorCode.SESSION_EXPIRED) {
                        tokenStore.clear()
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                canOfferBiometricUnlock = false,
                                activeSessionEmail = null,
                                errorMessage = "Stored session expired. Sign in with your password."
                            )
                        }
                        onInvalidSession()
                    } else {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                errorMessage = res.message,
                                isOfflineError = res.code == DesaErrorCode.NETWORK_OFFLINE
                            )
                        }
                    }
                }
            }
        }
    }
}
