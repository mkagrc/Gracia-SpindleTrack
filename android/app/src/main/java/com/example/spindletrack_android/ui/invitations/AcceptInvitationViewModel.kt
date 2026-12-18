package com.example.spindletrack_android.ui.invitations

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.spindletrack_android.auth.AuthErrorMapper
import com.example.spindletrack_android.auth.AuthViewModel
import com.example.spindletrack_android.auth.EmailNotVerifiedException
import com.example.spindletrack_android.data.invitations.InvitationRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AcceptInvitationViewModel(
    private val authViewModel: AuthViewModel
) : ViewModel() {

    private val repository = authViewModel.repository

    private val _uiState = MutableStateFlow(AcceptInvitationUiState())
    val uiState: StateFlow<AcceptInvitationUiState> = _uiState.asStateFlow()

    fun syncToken(token: String) {
        _uiState.update { AcceptInvitationStateRules.tokenSynced(it, token) }
    }

    fun accept(token: String) {
        val state = _uiState.value
        if (state.isBusy || state.isWaitingBusy) return
        if (token.isEmpty()) {
            _uiState.update {
                AcceptInvitationStateRules.acceptFailed(it, InvitationRules.MISSING_TOKEN_ACCEPT_MESSAGE)
            }
            return
        }
        _uiState.update { AcceptInvitationStateRules.acceptStarted(it) }
        viewModelScope.launch {
            try {
                val result = repository.acceptStaffInvitation(token)
                authViewModel.refreshSessionAfterInvitation(
                    clearPendingInvitation = true,
                    staffHomeNotice = InvitationRules.joinedAsStaffMessage(result.shopName)
                )
                _uiState.update { AcceptInvitationStateRules.acceptSucceeded(it) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                if (AuthErrorMapper.isUnauthorized(error)) {
                    _uiState.update { AcceptInvitationStateRules.unauthorizedReset(it) }
                    authViewModel.expireSession()
                    return@launch
                }
                val message = InvitationRules.invitationError(error)
                _uiState.update { AcceptInvitationStateRules.acceptFailed(it, message) }
            }
        }
    }

    fun resendVerification() {
        if (_uiState.value.isWaitingBusy || _uiState.value.isBusy) return
        _uiState.update { AcceptInvitationStateRules.waitingStarted(it) }
        viewModelScope.launch {
            try {
                authViewModel.resendVerificationForInvitation()
                _uiState.update { AcceptInvitationStateRules.waitingResendSucceeded(it) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                if (AuthErrorMapper.isUnauthorized(error)) {
                    _uiState.update { AcceptInvitationStateRules.unauthorizedReset(it) }
                    authViewModel.expireSession()
                    return@launch
                }
                val message = InvitationRules.apiErrorMessage(
                    error,
                    InvitationRules.WAITING_RESEND_FALLBACK
                )
                _uiState.update { AcceptInvitationStateRules.waitingFailed(it, message) }
            }
        }
    }

    fun checkVerification() {
        if (_uiState.value.isWaitingBusy || _uiState.value.isBusy) return
        _uiState.update { AcceptInvitationStateRules.waitingStarted(it) }
        viewModelScope.launch {
            try {
                authViewModel.checkVerificationForInvitation()
                _uiState.update { AcceptInvitationStateRules.waitingCheckSucceeded(it) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                if (error is EmailNotVerifiedException) {
                    _uiState.update {
                        AcceptInvitationStateRules.waitingFailed(
                            it,
                            InvitationRules.WAITING_STILL_UNVERIFIED
                        )
                    }
                    return@launch
                }
                if (AuthErrorMapper.isUnauthorized(error)) {
                    _uiState.update { AcceptInvitationStateRules.unauthorizedReset(it) }
                    authViewModel.expireSession()
                    return@launch
                }
                val message = InvitationRules.apiErrorMessage(
                    error,
                    InvitationRules.WAITING_CHECK_FALLBACK
                )
                _uiState.update { AcceptInvitationStateRules.waitingFailed(it, message) }
            }
        }
    }

    companion object {
        fun provideFactory(authViewModel: AuthViewModel): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AcceptInvitationViewModel(authViewModel) as T
                }
            }
    }
}
