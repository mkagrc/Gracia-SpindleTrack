package com.example.spindletrack_android.ui.invitations

import com.example.spindletrack_android.data.api.InboxInvitationDto
import com.example.spindletrack_android.data.invitations.InboxInvitationAction
import com.example.spindletrack_android.data.invitations.InvitationRules

enum class CustomerInvitationsToastType {
    SUCCESS,
    ERROR
}

data class CustomerInvitationsToast(
    val type: CustomerInvitationsToastType,
    val message: String,
    val id: Long = 0L
)

data class CustomerInvitationsUiState(
    val invitations: List<InboxInvitationDto>? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val isBusy: Boolean = false,
    val confirmTarget: InboxInvitationDto? = null,
    val confirmAction: InboxInvitationAction? = null,
    val confirmError: String? = null,
    val toast: CustomerInvitationsToast? = null
) {
    val shouldRedirectEmpty: Boolean
        get() = InvitationRules.shouldRedirectEmptyInbox(
            isLoading = isLoading,
            errorMessage = errorMessage,
            invitations = invitations
        )

    val pendingCount: Int
        get() = invitations?.size ?: 0
}

object CustomerInvitationsStateRules {
    fun fetchStarted(
        state: CustomerInvitationsUiState,
        refreshing: Boolean
    ): CustomerInvitationsUiState = state.copy(
        isLoading = !refreshing,
        isRefreshing = refreshing,
        errorMessage = null
    )

    fun fetchSucceeded(
        state: CustomerInvitationsUiState,
        invitations: List<InboxInvitationDto>
    ): CustomerInvitationsUiState = state.copy(
        invitations = invitations,
        isLoading = false,
        isRefreshing = false,
        errorMessage = null
    )

    fun fetchFailed(
        state: CustomerInvitationsUiState,
        message: String
    ): CustomerInvitationsUiState = state.copy(
        isLoading = false,
        isRefreshing = false,
        errorMessage = message
    )

    fun confirmOpened(
        state: CustomerInvitationsUiState,
        action: InboxInvitationAction,
        invitation: InboxInvitationDto
    ): CustomerInvitationsUiState = state.copy(
        confirmTarget = invitation,
        confirmAction = action,
        confirmError = null
    )

    fun confirmDismissed(state: CustomerInvitationsUiState): CustomerInvitationsUiState =
        state.copy(
            confirmTarget = null,
            confirmAction = null,
            confirmError = null
        )

    fun actionStarted(state: CustomerInvitationsUiState): CustomerInvitationsUiState =
        state.copy(
            isBusy = true,
            errorMessage = null,
            confirmError = null
        )

    fun actionFailed(
        state: CustomerInvitationsUiState,
        message: String,
        toast: CustomerInvitationsToast
    ): CustomerInvitationsUiState = state.copy(
        isBusy = false,
        confirmError = message,
        toast = toast
    )

    fun acceptSucceeded(state: CustomerInvitationsUiState): CustomerInvitationsUiState =
        state.copy(
            isBusy = false,
            confirmTarget = null,
            confirmAction = null,
            confirmError = null,
            errorMessage = null
        )

    fun declineSucceeded(
        state: CustomerInvitationsUiState,
        toast: CustomerInvitationsToast
    ): CustomerInvitationsUiState = state.copy(
        isBusy = false,
        confirmTarget = null,
        confirmAction = null,
        confirmError = null,
        errorMessage = null,
        toast = toast
    )

    fun toastDismissed(
        state: CustomerInvitationsUiState,
        toastId: Long
    ): CustomerInvitationsUiState = if (state.toast?.id == toastId) {
        state.copy(toast = null)
    } else {
        state
    }

    fun unauthorizedReset(state: CustomerInvitationsUiState): CustomerInvitationsUiState =
        state.copy(
            isLoading = false,
            isRefreshing = false,
            isBusy = false,
            confirmTarget = null,
            confirmAction = null,
            confirmError = null
        )
}
