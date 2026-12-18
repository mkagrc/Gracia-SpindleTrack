package com.example.spindletrack_android.data.invitations

import com.example.spindletrack_android.data.api.ApiErrorResponse
import com.example.spindletrack_android.data.api.InboxInvitationDto
import com.example.spindletrack_android.data.api.SessionJson
import com.example.spindletrack_android.data.orders.OrderFormatters
import retrofit2.HttpException
import java.io.ByteArrayOutputStream
import java.net.URI
import java.util.Locale

data class PendingInvitation(
    val token: String,
    val returnPath: String
)

data class InvitationDeepLink(
    val token: String,
    val returnPath: String
)

data class InvitationQueryParam(
    val value: String
)

enum class InboxInvitationAction(val apiPath: String) {
    ACCEPT("accept"),
    DECLINE("decline")
}

data class InvitationConfirmCopy(
    val title: String,
    val message: String,
    val confirmLabel: String,
    val danger: Boolean
)

object InvitationRules {
    const val PRODUCTION_HOST = "spindletrack.app"
    const val INVITATION_PATH = "/accept-invitation"
    const val RETURN_KEY = "spindletrack.invitationReturnTo"

    const val DEFAULT_ACTION_ERROR = "The request could not be completed. Please try again."
    const val INVITATION_FALLBACK_ERROR = "The invitation could not be accepted."
    const val SESSION_EXPIRED_ERROR =
        "Your sign-in session has expired or is invalid. Sign in again to continue."
    const val NOT_RECORDED = "Not recorded"
    const val THE_SHOP = "the shop"

    const val MISSING_TOKEN_MESSAGE =
        "This invitation link is missing its token. Ask the shop owner for a new link."
    const val MISSING_TOKEN_ACCEPT_MESSAGE =
        "This invitation link is missing its token. Ask the shop owner to create a new one."
    const val WAITING_RESEND_NOTICE =
        "Verification email sent. Open its link, then return here and check your status."
    const val WAITING_STILL_UNVERIFIED =
        "Your email is still waiting for verification. Open the verification link, then try again."
    const val WAITING_RESEND_FALLBACK = "The verification email could not be resent."
    const val WAITING_CHECK_FALLBACK = "Your verified session could not be refreshed."

    fun parseDeepLink(rawUrl: String?): InvitationDeepLink? {
        if (rawUrl.isNullOrBlank()) return null
        val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true)) return null
        val host = uri.host?.lowercase(Locale.ROOT) ?: return null
        if (host != PRODUCTION_HOST) return null
        if (uri.userInfo != null) return null
        if (uri.port != -1 && uri.port != 443) return null
        if (uri.rawPath != INVITATION_PATH) return null

        val rawQuery = uri.rawQuery
        val tokenParam = queryParam(rawQuery, "token")
        val returnPath = invitationPath(INVITATION_PATH, rawQuery)
        return InvitationDeepLink(
            token = tokenParam?.value.orEmpty(),
            returnPath = returnPath.ifEmpty { INVITATION_PATH }
        )
    }

    fun invitationPath(pathname: String, rawQuery: String?): String {
        if (pathname != INVITATION_PATH) return ""
        val query = rawQuery?.takeIf { queryParam(it, "token") != null }
        return if (query != null) "$INVITATION_PATH?$query" else INVITATION_PATH
    }

    fun queryParam(rawQuery: String?, name: String): InvitationQueryParam? {
        if (rawQuery == null) return null
        for (part in rawQuery.split('&')) {
            if (part.isEmpty()) continue
            val separator = part.indexOf('=')
            val rawName = if (separator >= 0) part.substring(0, separator) else part
            val rawValue = if (separator >= 0) part.substring(separator + 1) else ""
            if (decodeQueryComponent(rawName) == name) {
                return InvitationQueryParam(decodeQueryComponent(rawValue))
            }
        }
        return null
    }

    fun decodeQueryComponent(raw: String): String {
        val bytes = ByteArrayOutputStream()
        var index = 0
        while (index < raw.length) {
            val char = raw[index]
            when {
                char == '+' -> {
                    bytes.write(' '.code)
                    index += 1
                }

                char == '%' && index + 2 < raw.length -> {
                    val high = hexValue(raw[index + 1])
                    val low = hexValue(raw[index + 2])
                    if (high >= 0 && low >= 0) {
                        bytes.write(high * 16 + low)
                        index += 3
                    } else {
                        bytes.write(char.code)
                        index += 1
                    }
                }

                else -> {
                    val codePoint = raw.codePointAt(index)
                    val encoded = String(Character.toChars(codePoint)).toByteArray(Charsets.UTF_8)
                    bytes.write(encoded, 0, encoded.size)
                    index += Character.charCount(codePoint)
                }
            }
        }
        return bytes.toByteArray().toString(Charsets.UTF_8)
    }

    fun validatedReturnTarget(raw: String?): String? {
        if (raw.isNullOrEmpty()) return null
        if (!raw.startsWith(INVITATION_PATH)) return null
        if (raw.startsWith("//") || raw.contains('\\')) return null
        if (raw.any { it < ' ' || it == '\u007F' }) return null

        val fragmentIndex = raw.indexOf('#')
        val beforeFragment = if (fragmentIndex >= 0) raw.substring(0, fragmentIndex) else raw
        val fragment = if (fragmentIndex >= 0) raw.substring(fragmentIndex) else ""
        val queryIndex = beforeFragment.indexOf('?')
        val path = if (queryIndex >= 0) beforeFragment.substring(0, queryIndex) else beforeFragment
        val query = if (queryIndex >= 0) beforeFragment.substring(queryIndex + 1) else null
        if (path != INVITATION_PATH) return null

        return buildString {
            append(INVITATION_PATH)
            if (query != null) {
                append('?')
                append(query)
            }
            append(fragment)
        }
    }

    fun tokenFromReturnPath(raw: String?): String {
        val target = validatedReturnTarget(raw) ?: return ""
        val beforeFragment = target.substringBefore('#')
        val queryIndex = beforeFragment.indexOf('?')
        if (queryIndex < 0) return ""
        return queryParam(beforeFragment.substring(queryIndex + 1), "token")?.value.orEmpty()
    }

    fun postAuthDestination(
        role: String?,
        fallback: String?,
        storedReturn: String?
    ): String {
        validatedReturnTarget(storedReturn)?.let { return it }
        if (!fallback.isNullOrEmpty() && fallback.startsWith("/") && !fallback.startsWith("//")) {
            return fallback
        }
        return when (role?.uppercase(Locale.ROOT)) {
            "PLATFORM_ADMIN" -> "/admin/shops"
            "OWNER" -> "/owner"
            "STAFF" -> "/staff"
            "CUSTOMER" -> "/customer/orders"
            else -> "/"
        }
    }

    fun apiErrorMessage(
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
        return error.message?.takeIf { it.isNotBlank() } ?: fallback
    }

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
            401 -> SESSION_EXPIRED_ERROR
            403 -> message.ifEmpty {
                "You do not have permission to do this, or your shop is not active."
            }
            409 -> message.ifEmpty {
                "The shop status changed before this action completed. Refresh and try again."
            }
            else -> message.ifEmpty { fallback }
        }
    }

    fun invitationError(error: Throwable): String =
        invitationErrorMessage(apiErrorMessage(error, INVITATION_FALLBACK_ERROR))

    fun invitationErrorMessage(message: String): String {
        val lower = message.lowercase(Locale.ROOT)
        return when {
            lower.contains("different email") || lower.contains("does not match") ->
                "This invitation was sent to a different email address. Sign in with the invited email; the invited address is not displayed here."

            lower.contains("verified") || lower.contains("verify") ->
                "Verify your email address before accepting this invitation, then sign in again."

            lower.contains("expired") ->
                "This invitation has expired. Ask the shop owner to send a new invitation."

            lower.contains("revoked") || lower.contains("no longer available") ->
                "This invitation was revoked or is no longer available. Ask the shop owner for a new link."

            lower.contains("already been used") || lower.contains("already accepted") ->
                "This invitation has already been used."

            lower.contains("cannot join another shop") ||
                lower.contains("only an unassigned customer") ->
                "This account is an owner, admin, or is already assigned to another shop and cannot accept this invitation."

            lower.contains("invalid or no longer current") ->
                "This invitation link is invalid or no longer current. Ask the shop owner for a new link."

            else -> message
        }
    }

    fun joinedAsStaffMessage(shopName: String?): String {
        val shop = shopName?.takeIf { it.isNotBlank() } ?: THE_SHOP
        return "You joined $shop as staff."
    }

    fun inboxAcceptedMessage(resultShopName: String?, invitationShopName: String?): String {
        val shop = resultShopName?.takeIf { it.isNotBlank() }
            ?: invitationShopName?.takeIf { it.isNotBlank() }
            ?: THE_SHOP
        return "Welcome to $shop as staff."
    }

    fun declinedMessage(shopName: String?): String =
        "Invitation to ${shopName.orEmpty()} declined."

    fun inboxActionErrorFallback(action: InboxInvitationAction): String =
        "The invitation could not be ${action.apiPath}ed."

    fun formatDateTimeOrNotRecorded(raw: String?): String {
        val formatted = OrderFormatters.formatDateTime(raw)
        return if (formatted == "—") NOT_RECORDED else formatted
    }

    fun invitationSecondaryLine(invitation: InboxInvitationDto): String {
        val invited = formatDateTimeOrNotRecorded(invitation.invitedAt)
        val expires = formatDateTimeOrNotRecorded(invitation.expiresAt)
        return "Invited $invited \u00B7 Expires $expires"
    }

    fun confirmCopy(action: InboxInvitationAction, shopName: String): InvitationConfirmCopy =
        when (action) {
            InboxInvitationAction.ACCEPT -> InvitationConfirmCopy(
                title = "Accept shop invitation?",
                message = "Join \u201C$shopName\u201D? Your account will become staff for this shop.",
                confirmLabel = "Accept invitation",
                danger = false
            )

            InboxInvitationAction.DECLINE -> InvitationConfirmCopy(
                title = "Decline shop invitation?",
                message = "Decline the invitation to \u201C$shopName\u201D? The invitation will be removed from your pending inbox.",
                confirmLabel = "Decline invitation",
                danger = true
            )
        }

    fun hasPendingInvitations(invitations: List<InboxInvitationDto>?): Boolean =
        !invitations.isNullOrEmpty()

    fun shouldRedirectEmptyInbox(
        isLoading: Boolean,
        errorMessage: String?,
        invitations: List<InboxInvitationDto>?
    ): Boolean = !isLoading && errorMessage.isNullOrBlank() && invitations != null && invitations.isEmpty()

    fun badgeLabel(count: Int): String = if (count > 9) "9+" else count.coerceAtLeast(0).toString()

    private fun hexValue(char: Char): Int = when (char) {
        in '0'..'9' -> char - '0'
        in 'a'..'f' -> char - 'a' + 10
        in 'A'..'F' -> char - 'A' + 10
        else -> -1
    }
}
