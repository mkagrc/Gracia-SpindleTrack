package com.example.spindletrack_android.ui.invitations

import com.example.spindletrack_android.data.invitations.InvitationRules

data class AcceptInvitationUiState(
    val token: String = "",
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
    val isWaitingBusy: Boolean = false,
    val waitingError: String? = null,
    val waitingNotice: String? = null
)

object AcceptInvitationStateRules {
    fun tokenSynced(state: AcceptInvitationUiState, token: String): AcceptInvitationUiState =
        if (state.token == token) {
            state
        } else {
            state.copy(
                token = token,
                errorMessage = null,
                waitingError = null,
                waitingNotice = null
            )
        }

    fun acceptStarted(state: AcceptInvitationUiState): AcceptInvitationUiState =
        state.copy(isBusy = true, errorMessage = null)

    fun acceptFailed(state: AcceptInvitationUiState, message: String): AcceptInvitationUiState =
        state.copy(isBusy = false, errorMessage = message)

    fun acceptSucceeded(state: AcceptInvitationUiState): AcceptInvitationUiState =
        state.copy(isBusy = false, errorMessage = null)

    fun waitingStarted(state: AcceptInvitationUiState): AcceptInvitationUiState =
        state.copy(
            isWaitingBusy = true,
            waitingError = null,
            waitingNotice = null
        )

    fun waitingResendSucceeded(state: AcceptInvitationUiState): AcceptInvitationUiState =
        state.copy(
            isWaitingBusy = false,
            waitingError = null,
            waitingNotice = InvitationRules.WAITING_RESEND_NOTICE
        )

    fun waitingFailed(state: AcceptInvitationUiState, message: String): AcceptInvitationUiState =
        state.copy(
            isWaitingBusy = false,
            waitingError = message,
            waitingNotice = null
        )

    fun waitingCheckSucceeded(state: AcceptInvitationUiState): AcceptInvitationUiState =
        state.copy(
            isWaitingBusy = false,
            waitingError = null,
            waitingNotice = null
        )

    fun unauthorizedReset(state: AcceptInvitationUiState): AcceptInvitationUiState =
        state.copy(isBusy = false, isWaitingBusy = false)
}
