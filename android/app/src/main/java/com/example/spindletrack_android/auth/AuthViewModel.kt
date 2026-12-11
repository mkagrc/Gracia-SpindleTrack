package com.example.spindletrack_android.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.example.spindletrack_android.data.api.ApiClient
import com.example.spindletrack_android.data.api.AuthSessionResponse
import com.example.spindletrack_android.data.api.ProfileResponse
import com.example.spindletrack_android.data.profile.PendingProfileApplier
import com.example.spindletrack_android.data.profile.PendingProfileDraft
import com.example.spindletrack_android.data.profile.SharedPrefsPendingProfileStorage
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface AuthUiState {
    data object CheckingSession : AuthUiState

    data class Unauthenticated(
        val email: String = "",
        val password: String = "",
        val isLoading: Boolean = false,
        val isResendingVerification: Boolean = false,
        val errorMessage: String? = null,
        val needsVerification: Boolean = false,
        val resendCooldownSeconds: Int = 0,
        val snackbarMessage: String? = null
    ) : AuthUiState

    data class Authenticated(
        val session: AuthSessionResponse,
        val role: UserRole
    ) : AuthUiState
}

class AuthViewModel(
    val repository: AuthRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<AuthUiState>(AuthUiState.CheckingSession)
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private var resendCooldownUntilMs: Long = 0L
    private var resendCooldownJob: Job? = null

    init {
        checkExistingSession()
    }

    fun onEmailChanged(email: String) {
        val current = _uiState.value as? AuthUiState.Unauthenticated ?: return
        _uiState.value = current.copy(email = email, errorMessage = null)
    }

    fun onPasswordChanged(password: String) {
        val current = _uiState.value as? AuthUiState.Unauthenticated ?: return
        _uiState.value = current.copy(password = password, errorMessage = null)
    }

    fun consumeSnackbarMessage() {
        val current = _uiState.value as? AuthUiState.Unauthenticated ?: return
        if (current.snackbarMessage != null) {
            _uiState.value = current.copy(snackbarMessage = null)
        }
    }

    fun showUnauthenticatedNotice(message: String, prefillEmail: String? = null) {
        val current = _uiState.value as? AuthUiState.Unauthenticated ?: AuthUiState.Unauthenticated()
        _uiState.value = current.copy(
            email = prefillEmail ?: current.email,
            password = "",
            errorMessage = null,
            needsVerification = false,
            snackbarMessage = message
        )
    }

    fun signIn() {
        val current = _uiState.value as? AuthUiState.Unauthenticated ?: return
        if (current.isLoading || current.isResendingVerification) return

        val trimmedEmail = current.email.trim()
        val validationError = AuthValidation.validateEmail(trimmedEmail)
            ?: AuthValidation.validateSignInPassword(current.password)
        if (validationError != null) {
            _uiState.value = current.copy(errorMessage = validationError, needsVerification = false)
            return
        }

        _uiState.value = current.copy(
            isLoading = true,
            errorMessage = null,
            needsVerification = false
        )
        viewModelScope.launch {
            runCatching { repository.signIn(trimmedEmail, current.password) }
                .onSuccess { session ->
                    val role = UserRole.fromApiValue(session.role)
                    if (role == null) {
                        repository.signOut(clearDrafts = false)
                        updateUnauthenticated { state ->
                            state.copy(
                                isLoading = false,
                                errorMessage = AuthErrorMapper.toUserMessage(UnsupportedRoleException(session.role)),
                                needsVerification = false
                            )
                        }
                    } else {
                        _uiState.value = AuthUiState.Authenticated(session = session, role = role)
                    }
                }
                .onFailure { error ->
                    val isUnverified = error is EmailNotVerifiedException
                    updateUnauthenticated { state ->
                        state.copy(
                            isLoading = false,
                            errorMessage = AuthErrorMapper.toUserMessage(error),
                            needsVerification = isUnverified
                        )
                    }
                }
        }
    }

    fun resendVerificationEmail() {
        val current = _uiState.value as? AuthUiState.Unauthenticated ?: return
        if (current.isLoading || current.isResendingVerification) return
        if (current.resendCooldownSeconds > 0) return

        val trimmedEmail = current.email.trim()
        val emailError = AuthValidation.validateEmail(trimmedEmail)
        if (emailError != null || current.password.isBlank()) {
            _uiState.value = current.copy(
                errorMessage = "Enter your email and password first, then tap Resend verification email."
            )
            return
        }

        _uiState.value = current.copy(
            isResendingVerification = true,
            errorMessage = null
        )
        viewModelScope.launch {
            runCatching { repository.resendVerificationEmail(trimmedEmail, current.password) }
                .onSuccess { alreadyVerified ->
                    if (alreadyVerified) {
                        updateUnauthenticated { state ->
                            state.copy(
                                isResendingVerification = false,
                                needsVerification = false,
                                snackbarMessage = "Your email is already verified. Tap Sign in to continue."
                            )
                        }
                    } else {
                        startResendCooldown()
                        updateUnauthenticated { state ->
                            state.copy(
                                isResendingVerification = false,
                                snackbarMessage = "Verification email sent to $trimmedEmail."
                            )
                        }
                    }
                }
                .onFailure { error ->
                    updateUnauthenticated { state ->
                        state.copy(
                            isResendingVerification = false,
                            errorMessage = AuthErrorMapper.toUserMessage(error)
                        )
                    }
                }
        }
    }

    suspend fun createAccount(
        email: String,
        password: String,
        draft: PendingProfileDraft
    ) {
        repository.createAccount(email, password, draft)
    }

    suspend fun sendPasswordReset(email: String) {
        repository.sendPasswordReset(email)
    }

    suspend fun fetchProfile(): ProfileResponse = repository.getProfile()

    fun signOut() {
        repository.signOut(clearDrafts = true)
        resendCooldownJob?.cancel()
        resendCooldownUntilMs = 0L
        _uiState.value = AuthUiState.Unauthenticated()
    }

    fun expireSession() {
        repository.signOut(clearDrafts = true)
        resendCooldownJob?.cancel()
        resendCooldownUntilMs = 0L
        _uiState.value = AuthUiState.Unauthenticated(
            snackbarMessage = AuthErrorMapper.SESSION_EXPIRED_MESSAGE
        )
    }

    private fun startResendCooldown() {
        resendCooldownUntilMs = CooldownCalculator.nextCooldownUntilMs(System.currentTimeMillis())
        resendCooldownJob?.cancel()
        resendCooldownJob = viewModelScope.launch {
            while (true) {
                val remaining = CooldownCalculator.remainingSeconds(
                    resendCooldownUntilMs,
                    System.currentTimeMillis()
                )
                updateUnauthenticated { it.copy(resendCooldownSeconds = remaining) }
                if (remaining <= 0) break
                delay(1000L)
            }
        }
    }

    private inline fun updateUnauthenticated(
        transform: (AuthUiState.Unauthenticated) -> AuthUiState.Unauthenticated
    ) {
        val current = _uiState.value as? AuthUiState.Unauthenticated ?: return
        _uiState.value = transform(current)
    }

    private fun checkExistingSession() {
        if (!repository.hasSignedInUser()) {
            _uiState.value = AuthUiState.Unauthenticated()
            return
        }

        val cachedEmail = repository.currentUserEmail().orEmpty()
        viewModelScope.launch {
            runCatching { repository.restoreSession() }
                .onSuccess { session ->
                    if (session == null) {
                        _uiState.value = AuthUiState.Unauthenticated()
                    } else {
                        val role = UserRole.fromApiValue(session.role)
                        if (role == null) {
                            repository.signOut(clearDrafts = false)
                            _uiState.value = AuthUiState.Unauthenticated(
                                email = cachedEmail,
                                errorMessage = AuthErrorMapper.toUserMessage(UnsupportedRoleException(session.role))
                            )
                        } else {
                            _uiState.value = AuthUiState.Authenticated(session = session, role = role)
                        }
                    }
                }
                .onFailure { error ->
                    val isUnverified = error is EmailNotVerifiedException
                    _uiState.value = AuthUiState.Unauthenticated(
                        email = cachedEmail,
                        errorMessage = AuthErrorMapper.toUserMessage(error),
                        needsVerification = isUnverified
                    )
                }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
                val app = checkNotNull(extras[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]) {
                    "Application context is required to create AuthViewModel."
                }
                val firebaseAuth = FirebaseAuth.getInstance()
                val firebaseDatabase = FirebaseDatabase.getInstance()
                val retrofit = ApiClient.createRetrofit(firebaseAuth)
                val authApi = retrofit.create(com.example.spindletrack_android.data.api.AuthApi::class.java)
                val profileApi = retrofit.create(com.example.spindletrack_android.data.api.ProfileApi::class.java)
                val draftStorage = SharedPrefsPendingProfileStorage(app)
                val applier = PendingProfileApplier(draftStorage) { request ->
                    profileApi.updateProfile(request)
                }
                val repository = AuthRepository(
                    firebaseAuth = firebaseAuth,
                    authApi = authApi,
                    profileApi = profileApi,
                    pendingProfileApplier = applier,
                    firebaseDatabase = firebaseDatabase
                )
                return AuthViewModel(repository) as T
            }
        }
    }
}
