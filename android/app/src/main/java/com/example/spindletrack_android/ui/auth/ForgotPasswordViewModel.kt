package com.example.spindletrack_android.ui.auth

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.spindletrack_android.auth.AuthErrorMapper
import com.example.spindletrack_android.auth.AuthValidation
import com.example.spindletrack_android.auth.AuthViewModel
import com.example.spindletrack_android.auth.CooldownCalculator
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ForgotPasswordUiState(
    val email: String = "",
    val emailError: String? = null,
    val isLoading: Boolean = false,
    val cooldownSeconds: Int = 0,
    val snackbarMessage: String? = null
)

class ForgotPasswordViewModel(
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ForgotPasswordUiState(
            email = savedStateHandle[KEY_EMAIL] ?: ""
        )
    )
    val uiState: StateFlow<ForgotPasswordUiState> = _uiState.asStateFlow()

    private var cooldownJob: Job? = null

    init {
        val savedUntil = savedStateHandle.get<Long>(KEY_COOLDOWN_UNTIL) ?: 0L
        if (savedUntil > System.currentTimeMillis()) {
            startCooldown(savedUntil)
        }
    }

    fun onEmailChanged(email: String) {
        savedStateHandle[KEY_EMAIL] = email
        _uiState.value = _uiState.value.copy(email = email, emailError = null)
    }

    fun validateOnBlur() {
        val error = AuthValidation.validateEmail(_uiState.value.email)
        _uiState.value = _uiState.value.copy(emailError = error)
    }

    fun consumeSnackbar() {
        if (_uiState.value.snackbarMessage != null) {
            _uiState.value = _uiState.value.copy(snackbarMessage = null)
        }
    }

    fun sendResetLink(authViewModel: AuthViewModel, successMessage: String) {
        val state = _uiState.value
        if (state.isLoading || state.cooldownSeconds > 0) return

        val emailError = AuthValidation.validateEmail(state.email)
        if (emailError != null) {
            _uiState.value = state.copy(emailError = emailError)
            return
        }

        val trimmedEmail = state.email.trim()
        _uiState.value = state.copy(isLoading = true, emailError = null, snackbarMessage = null)
        viewModelScope.launch {
            runCatching { authViewModel.sendPasswordReset(trimmedEmail) }
                .onSuccess {
                    val untilMs = CooldownCalculator.nextCooldownUntilMs(System.currentTimeMillis())
                    savedStateHandle[KEY_COOLDOWN_UNTIL] = untilMs
                    startCooldown(untilMs)
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        snackbarMessage = successMessage
                    )
                }
                .onFailure { error ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        snackbarMessage = AuthErrorMapper.toUserMessage(error)
                    )
                }
        }
    }

    private fun startCooldown(untilMs: Long) {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            while (true) {
                val remaining = CooldownCalculator.remainingSeconds(untilMs, System.currentTimeMillis())
                _uiState.value = _uiState.value.copy(cooldownSeconds = remaining)
                if (remaining <= 0) break
                delay(1000L)
            }
        }
    }

    private companion object {
        const val KEY_EMAIL = "forgot_email"
        const val KEY_COOLDOWN_UNTIL = "forgot_cooldown_until"
    }
}
