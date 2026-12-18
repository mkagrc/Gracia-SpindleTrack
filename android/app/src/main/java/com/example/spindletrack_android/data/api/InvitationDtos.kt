package com.example.spindletrack_android.data.api

import kotlinx.serialization.Serializable

/** StaffManagementService.AcceptRequest. */
@Serializable
data class AcceptInvitationRequest(
    val token: String
)

/** StaffManagementService.AcceptResult. */
@Serializable
data class AcceptInvitationResultDto(
    val role: String? = null,
    val shopId: String? = null,
    val shopName: String? = null,
    val shopStatus: String? = null
)

/** StaffManagementService.InboxInvitation. */
@Serializable
data class InboxInvitationDto(
    val invitationId: String = "",
    val shopName: String = "",
    val invitedAt: String? = null,
    val expiresAt: String? = null
)

/** StaffManagementService.InvitationActionResult. */
@Serializable
data class InvitationActionResultDto(
    val invitationId: String = "",
    val status: String = ""
)
