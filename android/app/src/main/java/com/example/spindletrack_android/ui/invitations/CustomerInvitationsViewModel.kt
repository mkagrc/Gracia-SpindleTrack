package com.example.spindletrack_android.ui.invitations

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.spindletrack_android.auth.AuthErrorMapper
import com.example.spindletrack_android.auth.AuthRepository
import com.example.spindletrack_android.data.api.InboxInvitationDto
import com.example.spindletrack_android.data.invitations.InboxInvitationAction
import com.example.spindletrack_android.data.invitations.InvitationRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class CustomerInvitationsViewModel(
    private val repository: AuthRepository,
    private val onUnauthorized: () -> Unit,
    private val refreshSessionWithNotice: suspend (String) -> Unit
) : ViewModel() {

    private val _uiState = MutableStateFlow(CustomerInvitationsUiState())
    val uiState: StateFlow<CustomerInvitationsUiState> = _uiState.asStateFlow()

    private var loadInFlight = false
    private var reloadRequested = false
    private var toastCounter = 0L

    init {
        fetch(refreshing = false)
    }

    fun loadInitial() {
        if (loadInFlight) return
        fetch(refreshing = false)
    }

    fun refresh() {
        val state = _uiState.value
        if (loadInFlight || state.isBusy) return
        fetch(refreshing = true)
    }

    fun openAccept(invitation: InboxInvitationDto) {
        if (_uiState.value.isBusy) return
        _uiState.update {
            CustomerInvitationsStateRules.confirmOpened(
                it,
                InboxInvitationAction.ACCEPT,
                invitation
            )
        }
    }

    fun openDecline(invitation: InboxInvitationDto) {
        if (_uiState.value.isBusy) return
        _uiState.update {
            CustomerInvitationsStateRules.confirmOpened(
                it,
                InboxInvitationAction.DECLINE,
                invitation
            )
        }
    }

    fun dismissConfirm() {
        if (_uiState.value.isBusy) return
        _uiState.update { CustomerInvitationsStateRules.confirmDismissed(it) }
    }

    fun confirmAction() {
        val state = _uiState.value
        val target = state.confirmTarget ?: return
        val action = state.confirmAction ?: return
        if (state.isBusy) return
        _uiState.update { CustomerInvitationsStateRules.actionStarted(it) }
        viewModelScope.launch {
            try {
                when (action) {
                    InboxInvitationAction.ACCEPT -> {
                        repository.acceptMyInvitation(target.invitationId)
                        refreshSessionWithNotice(
                            InvitationRules.inboxAcceptedMessage(null, target.shopName)
                        )
                        _uiState.update { CustomerInvitationsStateRules.acceptSucceeded(it) }
                    }

                    InboxInvitationAction.DECLINE -> {
                        repository.declineMyInvitation(target.invitationId)
                        val toast = newToast(
                            CustomerInvitationsToastType.SUCCESS,
                            InvitationRules.declinedMessage(target.shopName)
                        )
                        _uiState.update {
                            CustomerInvitationsStateRules.declineSucceeded(it, toast)
                        }
                        reload()
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                if (AuthErrorMapper.isUnauthorized(error)) {
                    _uiState.update { CustomerInvitationsStateRules.unauthorizedReset(it) }
                    onUnauthorized()
                    return@launch
                }
                val message = InvitationRules.apiErrorMessage(
                    error,
                    InvitationRules.inboxActionErrorFallback(action)
                )
                val toast = newToast(CustomerInvitationsToastType.ERROR, message)
                _uiState.update {
                    CustomerInvitationsStateRules.actionFailed(it, message, toast)
                }
            }
        }
    }

    fun clearToast(toastId: Long) {
        _uiState.update { CustomerInvitationsStateRules.toastDismissed(it, toastId) }
    }

    private fun reload() {
        if (loadInFlight) {
            reloadRequested = true
        } else {
            fetch(refreshing = false)
        }
    }

    private fun fetch(refreshing: Boolean) {
        loadInFlight = true
        _uiState.update { CustomerInvitationsStateRules.fetchStarted(it, refreshing) }
        viewModelScope.launch {
            val result = try {
                Result.success(repository.listMyInvitations())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                Result.failure(error)
            }
            loadInFlight = false
            val shouldReload = reloadRequested
            reloadRequested = false

            result.exceptionOrNull()?.let { error ->
                if (AuthErrorMapper.isUnauthorized(error)) {
                    _uiState.update { CustomerInvitationsStateRules.unauthorizedReset(it) }
                    onUnauthorized()
                    return@launch
                }
                _uiState.update {
                    CustomerInvitationsStateRules.fetchFailed(
                        it,
                        InvitationRules.apiErrorMessage(error)
                    )
                }
                if (shouldReload) fetch(refreshing = false)
                return@launch
            }

            _uiState.update {
                CustomerInvitationsStateRules.fetchSucceeded(
                    it,
                    result.getOrDefault(emptyList())
                )
            }
            if (shouldReload) fetch(refreshing = false)
        }
    }

    private fun newToast(
        type: CustomerInvitationsToastType,
        message: String
    ): CustomerInvitationsToast {
        toastCounter += 1
        return CustomerInvitationsToast(type = type, message = message, id = toastCounter)
    }

    companion object {
        fun provideFactory(
            repository: AuthRepository,
            onUnauthorized: () -> Unit,
            refreshSessionWithNotice: suspend (String) -> Unit
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return CustomerInvitationsViewModel(
                    repository = repository,
                    onUnauthorized = onUnauthorized,
                    refreshSessionWithNotice = refreshSessionWithNotice
                ) as T
            }
        }
    }
}
