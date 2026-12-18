package com.example.spindletrack_android.ui.owner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.spindletrack_android.auth.AuthErrorMapper
import com.example.spindletrack_android.auth.AuthRepository
import com.example.spindletrack_android.data.api.StaffInvitationDto
import com.example.spindletrack_android.data.api.StaffMemberDto
import com.example.spindletrack_android.data.owner.OwnerStaffConfirmType
import com.example.spindletrack_android.data.owner.OwnerStaffInvitationTab
import com.example.spindletrack_android.data.owner.OwnerStaffRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class OwnerStaffViewModel(
    private val repository: AuthRepository,
    private val onUnauthorized: () -> Unit,
    private val onStaffChanged: () -> Unit = {}
) : ViewModel() {

    private val _uiState = MutableStateFlow(OwnerStaffUiState())
    val uiState: StateFlow<OwnerStaffUiState> = _uiState.asStateFlow()

    private var loadInFlight = false
    private var reloadRequested = false
    private var toastCounter = 0L

    init {
        loadInitial()
    }

    fun loadInitial() {
        if (loadInFlight) return
        fetch(refreshing = false)
    }

    fun requestRefresh() {
        val state = _uiState.value
        if (loadInFlight || state.isBusy) return
        fetch(refreshing = true)
    }

    fun onEmailChanged(value: String) {
        _uiState.update { OwnerStaffStateRules.emailChanged(it, value) }
    }

    fun submitInvite() {
        val state = _uiState.value
        if (state.isBusy) return
        val validation = OwnerStaffRules.validateEmail(state.email)
        if (validation != null) {
            _uiState.update { OwnerStaffStateRules.emailValidationFailed(it, validation) }
            return
        }
        val payload = OwnerStaffRules.invitePayload(state.email)
        _uiState.update { OwnerStaffStateRules.inviteStarted(it) }
        viewModelScope.launch {
            val response = try {
                repository.inviteStaff(payload)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                if (AuthErrorMapper.isUnauthorized(error)) {
                    _uiState.update { OwnerStaffStateRules.unauthorizedReset(it) }
                    onUnauthorized()
                    return@launch
                }
                val message = OwnerStaffRules.errorMessage(error)
                val toast = newToast(OwnerStaffToastType.ERROR, message)
                _uiState.update { OwnerStaffStateRules.inviteFailed(it, message, toast) }
                return@launch
            }
            val toast = newToast(
                OwnerStaffToastType.SUCCESS,
                OwnerStaffRules.inviteSuccessMessage(response.invitation.email.orEmpty())
            )
            _uiState.update { OwnerStaffStateRules.inviteSucceeded(it, response, toast) }
            onStaffChanged()
            reloadAfterMutation()
        }
    }

    fun selectInvitationTab(tab: OwnerStaffInvitationTab) {
        _uiState.update { OwnerStaffStateRules.invitationTabSelected(it, tab) }
    }

    fun showMoreInvitations() {
        _uiState.update { OwnerStaffStateRules.showMore(it) }
    }

    fun openRevokeConfirm(invitation: StaffInvitationDto) {
        if (_uiState.value.isBusy) return
        _uiState.update {
            OwnerStaffStateRules.confirmOpened(
                it,
                OwnerStaffStateRules.invitationConfirmTarget(invitation)
            )
        }
    }

    fun openDeactivateConfirm(member: StaffMemberDto) {
        if (_uiState.value.isBusy) return
        _uiState.update {
            OwnerStaffStateRules.confirmOpened(
                it,
                OwnerStaffStateRules.staffConfirmTarget(OwnerStaffConfirmType.DEACTIVATE, member)
            )
        }
    }

    fun openRemoveConfirm(member: StaffMemberDto) {
        if (_uiState.value.isBusy) return
        _uiState.update {
            OwnerStaffStateRules.confirmOpened(
                it,
                OwnerStaffStateRules.staffConfirmTarget(OwnerStaffConfirmType.REMOVE, member)
            )
        }
    }

    fun dismissConfirm() {
        if (_uiState.value.isBusy) return
        _uiState.update { OwnerStaffStateRules.confirmDismissed(it) }
    }

    fun confirmAction() {
        val state = _uiState.value
        val target = state.confirmTarget ?: return
        if (state.isBusy) return
        _uiState.update { OwnerStaffStateRules.confirmStarted(it) }
        viewModelScope.launch {
            val error: Throwable? = try {
                when (target.type) {
                    OwnerStaffConfirmType.REVOKE -> repository.revokeStaffInvitation(target.id)
                    OwnerStaffConfirmType.DEACTIVATE -> repository.deactivateStaff(target.id)
                    OwnerStaffConfirmType.REMOVE -> repository.removeStaff(target.id)
                }
                null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Throwable) {
                failure
            }
            if (error != null) {
                if (AuthErrorMapper.isUnauthorized(error)) {
                    _uiState.update { OwnerStaffStateRules.unauthorizedReset(it) }
                    onUnauthorized()
                    return@launch
                }
                val message = OwnerStaffRules.errorMessage(error)
                val toast = newToast(OwnerStaffToastType.ERROR, message)
                _uiState.update { OwnerStaffStateRules.confirmFailed(it, message, toast) }
                return@launch
            }
            val toast = newToast(
                OwnerStaffToastType.SUCCESS,
                OwnerStaffRules.confirmSuccessMessage(target.type, target.email, target.name)
            )
            _uiState.update { OwnerStaffStateRules.confirmSucceeded(it, toast) }
            onStaffChanged()
            reloadAfterMutation()
        }
    }

    fun copyInvitationLink(
        invitation: StaffInvitationDto,
        writeClipboard: (String) -> Boolean
    ) {
        val state = _uiState.value
        if (state.isBusy) return
        val cached = state.inviteLinks[invitation.id]
        if (!cached.isNullOrEmpty()) {
            deliverClipboard(invitation.email.orEmpty(), cached, writeClipboard)
            return
        }
        _uiState.update { OwnerStaffStateRules.resendStarted(it) }
        viewModelScope.launch {
            val response = try {
                repository.resendStaffInvitation(invitation.id)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                if (AuthErrorMapper.isUnauthorized(error)) {
                    _uiState.update { OwnerStaffStateRules.unauthorizedReset(it) }
                    onUnauthorized()
                    return@launch
                }
                val message = OwnerStaffRules.errorMessage(error)
                val toast = newToast(OwnerStaffToastType.ERROR, message)
                _uiState.update { OwnerStaffStateRules.resendFailed(it, message, toast) }
                return@launch
            }
            val link = response.inviteLink
            _uiState.update {
                OwnerStaffStateRules.resendSucceeded(it, invitation.id, link)
            }
            onStaffChanged()
            reloadAfterMutation()
            deliverClipboard(invitation.email.orEmpty(), link, writeClipboard)
        }
    }

    fun clearToast(toastId: Long) {
        _uiState.update { OwnerStaffStateRules.toastDismissed(it, toastId) }
    }

    private fun deliverClipboard(
        email: String,
        link: String,
        writeClipboard: (String) -> Boolean
    ) {
        val copied = runCatching { writeClipboard(link) }.getOrDefault(false)
        val toast = if (copied) {
            newToast(OwnerStaffToastType.SUCCESS, OwnerStaffRules.copySuccessMessage(email))
        } else {
            newToast(OwnerStaffToastType.ERROR, OwnerStaffRules.CLIPBOARD_UNAVAILABLE)
        }
        _uiState.update { OwnerStaffStateRules.toastUpdated(it, toast) }
    }

    private fun reloadAfterMutation() {
        if (loadInFlight) {
            reloadRequested = true
        } else {
            fetch(refreshing = false)
        }
    }

    private fun fetch(refreshing: Boolean) {
        loadInFlight = true
        _uiState.update { OwnerStaffStateRules.fetchStarted(it, refreshing) }
        viewModelScope.launch {
            val staffTask = async { safeCall { repository.listShopStaff() } }
            val invitationTask = async { safeCall { repository.listStaffInvitations() } }
            val staffResult = staffTask.await()
            val invitationResult = invitationTask.await()
            loadInFlight = false
            val shouldReload = reloadRequested
            reloadRequested = false

            val results = listOf(staffResult, invitationResult)
            if (results.any { result ->
                    result.exceptionOrNull()?.let(AuthErrorMapper::isUnauthorized) == true
                }
            ) {
                _uiState.update { OwnerStaffStateRules.unauthorizedReset(it) }
                onUnauthorized()
                return@launch
            }

            val error = results.firstNotNullOfOrNull { it.exceptionOrNull() }
            if (error != null) {
                _uiState.update {
                    OwnerStaffStateRules.fetchFailed(it, OwnerStaffRules.errorMessage(error))
                }
                if (shouldReload) fetch(refreshing = false)
                return@launch
            }

            _uiState.update {
                OwnerStaffStateRules.fetchSucceeded(
                    state = it,
                    staff = staffResult.getOrDefault(emptyList()),
                    invitations = invitationResult.getOrDefault(emptyList())
                )
            }
            if (shouldReload) fetch(refreshing = false)
        }
    }

    private suspend fun <T> safeCall(block: suspend () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            Result.failure(error)
        }

    private fun newToast(type: OwnerStaffToastType, message: String): OwnerStaffToast {
        toastCounter += 1
        return OwnerStaffToast(type = type, message = message, id = toastCounter)
    }

    companion object {
        fun provideFactory(
            repository: AuthRepository,
            onUnauthorized: () -> Unit,
            onStaffChanged: () -> Unit = {}
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return OwnerStaffViewModel(
                    repository = repository,
                    onUnauthorized = onUnauthorized,
                    onStaffChanged = onStaffChanged
                ) as T
            }
        }
    }
}
