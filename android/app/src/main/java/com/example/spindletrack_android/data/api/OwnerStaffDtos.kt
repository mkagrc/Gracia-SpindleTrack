package com.example.spindletrack_android.data.api

import kotlinx.serialization.Serializable

/** StaffManagementService.InvitationSummary. */
@Serializable
data class StaffInvitationDto(
    val id: String = "",
    val email: String? = null,
    val status: String = "",
    val expiresAt: String? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null
)

/** StaffManagementService.InvitationLink. */
@Serializable
data class StaffInvitationLinkDto(
    val invitation: StaffInvitationDto = StaffInvitationDto(),
    val inviteLink: String = ""
)

/** StaffManagementService.InviteRequest. */
@Serializable
data class StaffInviteRequest(
    val email: String
)
