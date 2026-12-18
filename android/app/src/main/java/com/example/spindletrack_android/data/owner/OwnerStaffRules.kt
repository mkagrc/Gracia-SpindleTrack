package com.example.spindletrack_android.data.owner

import com.example.spindletrack_android.auth.AuthErrorMapper
import com.example.spindletrack_android.data.api.ApiErrorResponse
import com.example.spindletrack_android.data.api.SessionJson
import com.example.spindletrack_android.data.api.StaffInvitationDto
import com.example.spindletrack_android.data.api.StaffInviteRequest
import com.example.spindletrack_android.data.api.StaffMemberDto
import com.example.spindletrack_android.data.orders.OrderFormatters
import retrofit2.HttpException
import java.time.Instant

enum class OwnerStaffInvitationTab {
    PENDING,
    HISTORY
}

enum class OwnerStaffConfirmType {
    REVOKE,
    DEACTIVATE,
    REMOVE
}

enum class OwnerStaffState {
    DEACTIVATED,
    ONLINE,
    OFFLINE
}

data class OwnerStaffConfirmCopy(
    val title: String,
    val message: String,
    val confirmLabel: String,
    val danger: Boolean = true
)

object OwnerStaffRules {
    const val DEFAULT_ACTION_ERROR = "The request could not be completed. Please try again."
    const val EMAIL_REQUIRED = "An email address is required."
    const val EMAIL_INVALID = "Enter a valid email address."
    const val NOT_RECORDED = "Not recorded"
    const val CLIPBOARD_UNAVAILABLE =
        "Clipboard access is unavailable. Select and copy the invitation link shown below."
    const val ONLINE_NOW = "Online now"
    const val LAST_SEEN_PREFIX = "Last seen "
    const val MEMBER_FALLBACK = "Staff member"
    const val MAX_VISIBLE_INVITATIONS = 10

    private val emailPattern = Regex(
        "^[A-Za-z0-9.!#\$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?" +
            "(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)*$"
    )

    fun validateEmail(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return EMAIL_REQUIRED
        if (!emailPattern.matches(trimmed)) return EMAIL_INVALID
        return null
    }

    fun invitePayload(raw: String): StaffInviteRequest = StaffInviteRequest(raw.trim())

    fun staffInitial(name: String?, email: String?): String {
        val source = name?.takeIf { it.isNotEmpty() } ?: email.orEmpty()
        val first = source.trim().firstOrNull() ?: return "S"
        return first.uppercase().ifEmpty { "S" }
    }

    fun staffInitial(member: StaffMemberDto): String = staffInitial(member.name, member.email)

    fun staffDisplayName(member: StaffMemberDto): String =
        member.name?.takeIf { it.isNotEmpty() } ?: MEMBER_FALLBACK

    fun staffState(member: StaffMemberDto): OwnerStaffState = when {
        !member.active -> OwnerStaffState.DEACTIVATED
        member.online -> OwnerStaffState.ONLINE
        else -> OwnerStaffState.OFFLINE
    }

    fun staffStateLabel(state: OwnerStaffState): String = when (state) {
        OwnerStaffState.DEACTIVATED -> "Deactivated"
        OwnerStaffState.ONLINE -> "Online"
        OwnerStaffState.OFFLINE -> "Offline"
    }

    fun formatLastSeen(lastSeen: Long?): String {
        if (lastSeen == null) return NOT_RECORDED
        val iso = Instant.ofEpochMilli(lastSeen).toString()
        return formatDateTimeOrNotRecorded(iso)
    }

    fun staffPresenceText(member: StaffMemberDto): String =
        if (member.online) ONLINE_NOW else LAST_SEEN_PREFIX + formatLastSeen(member.lastSeen)

    fun formatDateTimeOrNotRecorded(raw: String?): String {
        val formatted = OrderFormatters.formatDateTime(raw)
        return if (formatted == "—") NOT_RECORDED else formatted
    }

    fun invitationDateValue(invitation: StaffInvitationDto): String? =
        if (invitation.status == "PENDING") {
            invitation.expiresAt
        } else {
            invitation.updatedAt?.takeIf { it.isNotBlank() } ?: invitation.createdAt
        }

    fun formatInvitationDate(invitation: StaffInvitationDto): String =
        formatDateTimeOrNotRecorded(invitationDateValue(invitation))

    fun pendingInvitations(invitations: List<StaffInvitationDto>): List<StaffInvitationDto> =
        invitations.filter { it.status == "PENDING" }

    fun historyInvitations(invitations: List<StaffInvitationDto>): List<StaffInvitationDto> =
        invitations.filter { it.status != "PENDING" }

    fun filteredInvitations(
        invitations: List<StaffInvitationDto>,
        tab: OwnerStaffInvitationTab
    ): List<StaffInvitationDto> = when (tab) {
        OwnerStaffInvitationTab.PENDING -> pendingInvitations(invitations)
        OwnerStaffInvitationTab.HISTORY -> historyInvitations(invitations)
    }

    fun visibleInvitations(
        invitations: List<StaffInvitationDto>,
        tab: OwnerStaffInvitationTab,
        showHistory: Boolean
    ): List<StaffInvitationDto> {
        val filtered = filteredInvitations(invitations, tab)
        return if (showHistory) filtered else filtered.take(MAX_VISIBLE_INVITATIONS)
    }

    fun hasMoreInvitations(
        invitations: List<StaffInvitationDto>,
        tab: OwnerStaffInvitationTab,
        showHistory: Boolean
    ): Boolean = !showHistory && filteredInvitations(invitations, tab).size > MAX_VISIBLE_INVITATIONS

    fun confirmCopy(
        type: OwnerStaffConfirmType,
        email: String?,
        name: String?
    ): OwnerStaffConfirmCopy {
        val inviteEmail = email.orEmpty()
        val memberSubject = name?.takeIf { it.isNotEmpty() } ?: email.orEmpty()
        return when (type) {
            OwnerStaffConfirmType.REVOKE -> OwnerStaffConfirmCopy(
                title = "Revoke invitation?",
                message = "Revoke the pending staff invitation for $inviteEmail? Its link will stop working.",
                confirmLabel = "Revoke"
            )
            OwnerStaffConfirmType.DEACTIVATE -> OwnerStaffConfirmCopy(
                title = "Deactivate staff account?",
                message = "Deactivate $memberSubject? They will lose access immediately.",
                confirmLabel = "Deactivate"
            )
            OwnerStaffConfirmType.REMOVE -> OwnerStaffConfirmCopy(
                title = "Remove staff member?",
                message = "Remove $memberSubject from this shop? Their staff role will be revoked.",
                confirmLabel = "Remove"
            )
        }
    }

    fun confirmActionDescription(type: OwnerStaffConfirmType): String = when (type) {
        OwnerStaffConfirmType.REVOKE -> "invitation revoked"
        OwnerStaffConfirmType.DEACTIVATE -> "staff account deactivated"
        OwnerStaffConfirmType.REMOVE -> "staff member removed from this shop"
    }

    fun confirmSuccessMessage(
        type: OwnerStaffConfirmType,
        email: String?,
        name: String?
    ): String {
        val subject = email?.takeIf { it.isNotEmpty() }
            ?: name?.takeIf { it.isNotEmpty() }
            ?: MEMBER_FALLBACK
        return "$subject: ${confirmActionDescription(type)}."
    }

    fun inviteSuccessMessage(email: String): String =
        "Invitation link created for $email. Copy and share it with the invitee; no email was sent."

    fun copySuccessMessage(email: String): String =
        "Invitation link copied for $email."

    fun serverErrorMessage(
        status: Int?,
        backendMessage: String?,
        code: String?,
        fallback: String = DEFAULT_ACTION_ERROR
    ): String {
        val message = backendMessage?.takeIf { it.isNotBlank() }.orEmpty()
        if (code == "SHOP_NOT_ACTIVE") {
            return message.ifEmpty {
                "This shop is not active yet. Shop operations are currently blocked."
            }
        }
        return when (status) {
            401 -> "Your sign-in session has expired or is invalid. Sign in again to continue."
            403 -> message.ifEmpty {
                "You do not have permission to do this, or your shop is not active."
            }
            409 -> message.ifEmpty {
                "The shop status changed before this action completed. Refresh and try again."
            }
            else -> message.ifEmpty { fallback }
        }
    }

    fun errorMessage(
        error: Throwable,
        fallback: String = DEFAULT_ACTION_ERROR
    ): String {
        if (error is HttpException) {
            val raw = runCatching { error.response()?.errorBody()?.string() }.getOrNull()
            val parsed = raw?.takeIf { it.isNotBlank() }?.let { body ->
                runCatching {
                    SessionJson.json.decodeFromString(ApiErrorResponse.serializer(), body)
                }.getOrNull()
            }
            return serverErrorMessage(error.code(), parsed?.message, parsed?.code, fallback)
        }
        return AuthErrorMapper.toUserMessage(error)
    }
}
