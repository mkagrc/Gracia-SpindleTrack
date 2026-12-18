package com.example.spindletrack_android.ui.owner

import com.example.spindletrack_android.data.api.StaffInvitationDto
import com.example.spindletrack_android.data.api.StaffInvitationLinkDto
import com.example.spindletrack_android.data.api.StaffMemberDto
import com.example.spindletrack_android.data.owner.OwnerStaffConfirmType
import com.example.spindletrack_android.data.owner.OwnerStaffInvitationTab

enum class OwnerStaffToastType {
    SUCCESS,
    ERROR
}

data class OwnerStaffToast(
    val type: OwnerStaffToastType,
    val message: String,
    val id: Long = 0L
)

data class OwnerStaffConfirmTarget(
    val type: OwnerStaffConfirmType,
    val id: String,
    val email: String? = null,
    val name: String? = null
)

data class OwnerStaffUiState(
    val staff: List<StaffMemberDto>? = null,
    val invitations: List<StaffInvitationDto>? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val isBusy: Boolean = false,
    val email: String = "",
    val emailError: String? = null,
    val inviteLinks: Map<String, String> = emptyMap(),
    val confirmTarget: OwnerStaffConfirmTarget? = null,
    val confirmError: String? = null,
    val toast: OwnerStaffToast? = null,
    val invitationTab: OwnerStaffInvitationTab = OwnerStaffInvitationTab.PENDING,
    val showHistory: Boolean = false
)

object OwnerStaffStateRules {
    fun emailChanged(state: OwnerStaffUiState, value: String): OwnerStaffUiState =
        state.copy(email = value, emailError = null)

    fun emailValidationFailed(state: OwnerStaffUiState, message: String): OwnerStaffUiState =
        state.copy(emailError = message)

    fun inviteStarted(state: OwnerStaffUiState): OwnerStaffUiState =
        state.copy(isBusy = true, errorMessage = null, emailError = null)

    fun inviteSucceeded(
        state: OwnerStaffUiState,
        response: StaffInvitationLinkDto,
        toast: OwnerStaffToast
    ): OwnerStaffUiState = state.copy(
        isBusy = false,
        email = "",
        emailError = null,
        errorMessage = null,
        inviteLinks = state.inviteLinks + (response.invitation.id to response.inviteLink),
        toast = toast
    )

    fun inviteFailed(
        state: OwnerStaffUiState,
        message: String,
        toast: OwnerStaffToast
    ): OwnerStaffUiState = state.copy(
        isBusy = false,
        errorMessage = message,
        toast = toast
    )

    fun resendStarted(state: OwnerStaffUiState): OwnerStaffUiState =
        state.copy(isBusy = true)

    fun resendSucceeded(
        state: OwnerStaffUiState,
        invitationId: String,
        link: String
    ): OwnerStaffUiState = state.copy(
        isBusy = false,
        inviteLinks = state.inviteLinks + (invitationId to link)
    )

    fun resendFailed(
        state: OwnerStaffUiState,
        message: String,
        toast: OwnerStaffToast
    ): OwnerStaffUiState = state.copy(
        isBusy = false,
        errorMessage = message,
        toast = toast
    )

    fun toastUpdated(state: OwnerStaffUiState, toast: OwnerStaffToast): OwnerStaffUiState =
        state.copy(toast = toast)

    fun toastDismissed(state: OwnerStaffUiState, toastId: Long): OwnerStaffUiState =
        if (state.toast?.id == toastId) state.copy(toast = null) else state

    fun confirmOpened(
        state: OwnerStaffUiState,
        target: OwnerStaffConfirmTarget
    ): OwnerStaffUiState = state.copy(confirmTarget = target, confirmError = null)

    fun confirmDismissed(state: OwnerStaffUiState): OwnerStaffUiState =
        state.copy(confirmTarget = null, confirmError = null)

    fun confirmStarted(state: OwnerStaffUiState): OwnerStaffUiState =
        state.copy(isBusy = true, errorMessage = null, confirmError = null)

    fun confirmSucceeded(
        state: OwnerStaffUiState,
        toast: OwnerStaffToast
    ): OwnerStaffUiState = state.copy(
        isBusy = false,
        errorMessage = null,
        confirmTarget = null,
        confirmError = null,
        toast = toast
    )

    fun confirmFailed(
        state: OwnerStaffUiState,
        message: String,
        toast: OwnerStaffToast
    ): OwnerStaffUiState = state.copy(
        isBusy = false,
        confirmError = message,
        toast = toast
    )

    fun fetchStarted(state: OwnerStaffUiState, refreshing: Boolean): OwnerStaffUiState =
        state.copy(
            isLoading = !refreshing,
            isRefreshing = refreshing,
            errorMessage = null
        )

    fun fetchSucceeded(
        state: OwnerStaffUiState,
        staff: List<StaffMemberDto>,
        invitations: List<StaffInvitationDto>
    ): OwnerStaffUiState = state.copy(
        staff = staff,
        invitations = invitations,
        isLoading = false,
        isRefreshing = false,
        errorMessage = null
    )

    fun fetchFailed(state: OwnerStaffUiState, message: String): OwnerStaffUiState =
        state.copy(
            isLoading = false,
            isRefreshing = false,
            errorMessage = message
        )

    fun unauthorizedReset(state: OwnerStaffUiState): OwnerStaffUiState =
        state.copy(isLoading = false, isRefreshing = false, isBusy = false)

    fun invitationTabSelected(
        state: OwnerStaffUiState,
        tab: OwnerStaffInvitationTab
    ): OwnerStaffUiState = state.copy(invitationTab = tab, showHistory = false)

    fun showMore(state: OwnerStaffUiState): OwnerStaffUiState = state.copy(showHistory = true)

    fun invitationConfirmTarget(invitation: StaffInvitationDto): OwnerStaffConfirmTarget =
        OwnerStaffConfirmTarget(
            type = OwnerStaffConfirmType.REVOKE,
            id = invitation.id,
            email = invitation.email
        )

    fun staffConfirmTarget(
        type: OwnerStaffConfirmType,
        member: StaffMemberDto
    ): OwnerStaffConfirmTarget = OwnerStaffConfirmTarget(
        type = type,
        id = member.id,
        email = member.email,
        name = member.name
    )
}
