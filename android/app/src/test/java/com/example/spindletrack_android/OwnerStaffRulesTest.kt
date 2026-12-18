package com.example.spindletrack_android

import com.example.spindletrack_android.data.api.SessionJson
import com.example.spindletrack_android.data.api.StaffInvitationDto
import com.example.spindletrack_android.data.api.StaffInvitationLinkDto
import com.example.spindletrack_android.data.api.StaffInviteRequest
import com.example.spindletrack_android.data.api.StaffMemberDto
import com.example.spindletrack_android.data.owner.OwnerStaffConfirmType
import com.example.spindletrack_android.data.owner.OwnerStaffInvitationTab
import com.example.spindletrack_android.data.owner.OwnerStaffRules
import com.example.spindletrack_android.data.owner.OwnerStaffState
import com.example.spindletrack_android.ui.owner.OwnerStaffConfirmTarget
import com.example.spindletrack_android.ui.owner.OwnerStaffStateRules
import com.example.spindletrack_android.ui.owner.OwnerStaffToast
import com.example.spindletrack_android.ui.owner.OwnerStaffToastType
import com.example.spindletrack_android.ui.owner.OwnerStaffUiState
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.time.Instant

class OwnerStaffRulesTest {

    private fun member(
        id: String = "staff-1",
        name: String? = "Alice Cruz",
        email: String? = "alice@example.com",
        active: Boolean = true,
        online: Boolean = false,
        lastSeen: Long? = null
    ) = StaffMemberDto(
        id = id,
        name = name,
        email = email,
        active = active,
        online = online,
        lastSeen = lastSeen
    )

    private fun invitation(
        id: String = "inv-1",
        email: String? = "staff@example.com",
        status: String = "PENDING",
        expiresAt: String? = "2026-01-09T03:04:05Z",
        createdAt: String? = "2026-01-02T03:04:05Z",
        updatedAt: String? = null
    ) = StaffInvitationDto(
        id = id,
        email = email,
        status = status,
        expiresAt = expiresAt,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun httpError(status: Int, body: String? = null): HttpException {
        val responseBody = (body ?: "").toResponseBody("application/json".toMediaType())
        return HttpException(Response.error<Any>(status, responseBody))
    }

    private fun toast(type: OwnerStaffToastType = OwnerStaffToastType.SUCCESS, message: String = "ok", id: Long = 1L) =
        OwnerStaffToast(type = type, message = message, id = id)

    @Test
    fun `email validation matches backend messages and trims input`() {
        assertEquals(OwnerStaffRules.EMAIL_REQUIRED, OwnerStaffRules.validateEmail(""))
        assertEquals(OwnerStaffRules.EMAIL_REQUIRED, OwnerStaffRules.validateEmail("   "))
        assertEquals(OwnerStaffRules.EMAIL_INVALID, OwnerStaffRules.validateEmail("not-an-email"))
        assertEquals(OwnerStaffRules.EMAIL_INVALID, OwnerStaffRules.validateEmail("staff@"))
        assertEquals(OwnerStaffRules.EMAIL_INVALID, OwnerStaffRules.validateEmail("@example.com"))
        assertEquals(OwnerStaffRules.EMAIL_INVALID, OwnerStaffRules.validateEmail("staff name@example.com"))
        assertEquals(OwnerStaffRules.EMAIL_INVALID, OwnerStaffRules.validateEmail("staff@example..com"))
        assertNull(OwnerStaffRules.validateEmail("staff@example.com"))
        assertNull(OwnerStaffRules.validateEmail("  staff@example.com  "))
    }

    @Test
    fun `invite payload trims email and maps request shape`() {
        val payload = OwnerStaffRules.invitePayload("  staff@example.com  ")
        assertEquals("staff@example.com", payload.email)

        val encoded = SessionJson.json
            .encodeToString(StaffInviteRequest.serializer(), payload)
        val obj = SessionJson.json.parseToJsonElement(encoded).jsonObject
        assertEquals("staff@example.com", obj["email"]?.jsonPrimitive?.content)
    }

    @Test
    fun `staff initials display names and presence text mirror website helpers`() {
        assertEquals("A", OwnerStaffRules.staffInitial("  alice ", "alice@example.com"))
        assertEquals("B", OwnerStaffRules.staffInitial("", "bob@example.com"))
        assertEquals("B", OwnerStaffRules.staffInitial(null, "bob@example.com"))
        assertEquals("S", OwnerStaffRules.staffInitial(null, null))
        assertEquals("S", OwnerStaffRules.staffInitial("   ", "   "))
        assertEquals("A", OwnerStaffRules.staffInitial(member()))

        assertEquals("Alice Cruz", OwnerStaffRules.staffDisplayName(member()))
        assertEquals(OwnerStaffRules.MEMBER_FALLBACK, OwnerStaffRules.staffDisplayName(member(name = null)))
        assertEquals(OwnerStaffRules.MEMBER_FALLBACK, OwnerStaffRules.staffDisplayName(member(name = "")))

        assertEquals(OwnerStaffState.DEACTIVATED, OwnerStaffRules.staffState(member(active = false, online = true)))
        assertEquals(OwnerStaffState.ONLINE, OwnerStaffRules.staffState(member(active = true, online = true)))
        assertEquals(OwnerStaffState.OFFLINE, OwnerStaffRules.staffState(member(active = true, online = false)))
        assertEquals("Deactivated", OwnerStaffRules.staffStateLabel(OwnerStaffState.DEACTIVATED))
        assertEquals("Online", OwnerStaffRules.staffStateLabel(OwnerStaffState.ONLINE))
        assertEquals("Offline", OwnerStaffRules.staffStateLabel(OwnerStaffState.OFFLINE))
    }

    @Test
    fun `last seen and presence labels format manila time with not recorded fallback`() {
        assertEquals("Not recorded", OwnerStaffRules.formatLastSeen(null))
        val millis = Instant.parse("2026-01-02T03:04:05Z").toEpochMilli()
        assertEquals("Jan 2, 2026, 11:04 AM", OwnerStaffRules.formatLastSeen(millis))

        assertEquals("Online now", OwnerStaffRules.staffPresenceText(member(online = true, lastSeen = millis)))
        assertEquals("Last seen Jan 2, 2026, 11:04 AM", OwnerStaffRules.staffPresenceText(member(lastSeen = millis)))
        assertEquals("Last seen Not recorded", OwnerStaffRules.staffPresenceText(member(lastSeen = null)))
        assertEquals("Not recorded", OwnerStaffRules.formatDateTimeOrNotRecorded(null))
        assertEquals("Not recorded", OwnerStaffRules.formatDateTimeOrNotRecorded("not-a-date"))
        assertEquals("Jan 2, 2026, 11:04 AM", OwnerStaffRules.formatDateTimeOrNotRecorded("2026-01-02T03:04:05Z"))
    }

    @Test
    fun `invitation date values and tabs follow website grouping`() {
        val pending = invitation(status = "PENDING", expiresAt = "2026-01-09T03:04:05Z")
        val accepted = invitation(
            id = "inv-2",
            status = "ACCEPTED",
            updatedAt = "2026-01-05T03:04:05Z",
            createdAt = "2026-01-02T03:04:05Z"
        )
        val revoked = invitation(
            id = "inv-3",
            status = "REVOKED",
            updatedAt = "   ",
            createdAt = "2026-01-03T03:04:05Z"
        )

        assertEquals(pending.expiresAt, OwnerStaffRules.invitationDateValue(pending))
        assertEquals(accepted.updatedAt, OwnerStaffRules.invitationDateValue(accepted))
        assertEquals(revoked.createdAt, OwnerStaffRules.invitationDateValue(revoked))
        assertEquals("Jan 9, 2026, 11:04 AM", OwnerStaffRules.formatInvitationDate(pending))
        assertEquals("Jan 5, 2026, 11:04 AM", OwnerStaffRules.formatInvitationDate(accepted))
        assertEquals("Jan 3, 2026, 11:04 AM", OwnerStaffRules.formatInvitationDate(revoked))

        val list = listOf(pending, accepted, revoked)
        assertEquals(listOf(pending), OwnerStaffRules.pendingInvitations(list))
        assertEquals(listOf(accepted, revoked), OwnerStaffRules.historyInvitations(list))
        assertEquals(listOf(pending), OwnerStaffRules.filteredInvitations(list, OwnerStaffInvitationTab.PENDING))
        assertEquals(
            listOf(accepted, revoked),
            OwnerStaffRules.filteredInvitations(list, OwnerStaffInvitationTab.HISTORY)
        )
    }

    @Test
    fun `invitation visibility slices first ten and show more reveals all`() {
        val pending = (1..12).map { invitation(id = "inv-$it") }
        val selected = OwnerStaffRules.visibleInvitations(
            pending,
            OwnerStaffInvitationTab.PENDING,
            showHistory = false
        )
        assertEquals(10, selected.size)
        assertEquals("inv-1", selected.first().id)
        assertTrue(OwnerStaffRules.hasMoreInvitations(pending, OwnerStaffInvitationTab.PENDING, false))

        val expanded = OwnerStaffRules.visibleInvitations(
            pending,
            OwnerStaffInvitationTab.PENDING,
            showHistory = true
        )
        assertEquals(12, expanded.size)
        assertFalse(OwnerStaffRules.hasMoreInvitations(pending, OwnerStaffInvitationTab.PENDING, true))

        val exact = (1..10).map { invitation(id = "exact-$it") }
        assertEquals(
            10,
            OwnerStaffRules.visibleInvitations(exact, OwnerStaffInvitationTab.PENDING, false).size
        )
        assertFalse(OwnerStaffRules.hasMoreInvitations(exact, OwnerStaffInvitationTab.PENDING, false))

        val history = listOf(
            invitation(id = "h1", status = "ACCEPTED"),
            invitation(id = "h2", status = "REVOKED")
        )
        assertEquals(
            2,
            OwnerStaffRules.visibleInvitations(history, OwnerStaffInvitationTab.HISTORY, false).size
        )
        assertEquals(
            emptyList<StaffInvitationDto>(),
            OwnerStaffRules.visibleInvitations(history, OwnerStaffInvitationTab.PENDING, false)
        )
    }

    @Test
    fun `confirm dialog copy matches website wording`() {
        val revoke = OwnerStaffRules.confirmCopy(
            OwnerStaffConfirmType.REVOKE,
            "staff@example.com",
            null
        )
        assertEquals("Revoke invitation?", revoke.title)
        assertEquals(
            "Revoke the pending staff invitation for staff@example.com? Its link will stop working.",
            revoke.message
        )
        assertEquals("Revoke", revoke.confirmLabel)
        assertTrue(revoke.danger)

        val deactivate = OwnerStaffRules.confirmCopy(
            OwnerStaffConfirmType.DEACTIVATE,
            "alice@example.com",
            "Alice Cruz"
        )
        assertEquals("Deactivate staff account?", deactivate.title)
        assertEquals("Deactivate Alice Cruz? They will lose access immediately.", deactivate.message)
        assertEquals("Deactivate", deactivate.confirmLabel)

        val deactivateFallback = OwnerStaffRules.confirmCopy(
            OwnerStaffConfirmType.DEACTIVATE,
            "alice@example.com",
            null
        )
        assertEquals(
            "Deactivate alice@example.com? They will lose access immediately.",
            deactivateFallback.message
        )

        val remove = OwnerStaffRules.confirmCopy(
            OwnerStaffConfirmType.REMOVE,
            "alice@example.com",
            "Alice Cruz"
        )
        assertEquals("Remove staff member?", remove.title)
        assertEquals(
            "Remove Alice Cruz from this shop? Their staff role will be revoked.",
            remove.message
        )
        assertEquals("Remove", remove.confirmLabel)
    }

    @Test
    fun `success messages match website toast wording`() {
        assertEquals(
            "staff@example.com: invitation revoked.",
            OwnerStaffRules.confirmSuccessMessage(
                OwnerStaffConfirmType.REVOKE,
                "staff@example.com",
                null
            )
        )
        assertEquals(
            "alice@example.com: staff account deactivated.",
            OwnerStaffRules.confirmSuccessMessage(
                OwnerStaffConfirmType.DEACTIVATE,
                "alice@example.com",
                "Alice Cruz"
            )
        )
        assertEquals(
            "Alice Cruz: staff member removed from this shop.",
            OwnerStaffRules.confirmSuccessMessage(
                OwnerStaffConfirmType.REMOVE,
                null,
                "Alice Cruz"
            )
        )
        assertEquals(
            "Staff member: staff member removed from this shop.",
            OwnerStaffRules.confirmSuccessMessage(OwnerStaffConfirmType.REMOVE, null, null)
        )
        assertEquals(
            "Invitation link created for staff@example.com. Copy and share it with the invitee; no email was sent.",
            OwnerStaffRules.inviteSuccessMessage("staff@example.com")
        )
        assertEquals(
            "Invitation link copied for staff@example.com.",
            OwnerStaffRules.copySuccessMessage("staff@example.com")
        )
        assertEquals(
            "Clipboard access is unavailable. Select and copy the invitation link shown below.",
            OwnerStaffRules.CLIPBOARD_UNAVAILABLE
        )
    }

    @Test
    fun `server and http error mapping mirrors website apiErrorMessage`() {
        assertEquals(
            "Your sign-in session has expired or is invalid. Sign in again to continue.",
            OwnerStaffRules.serverErrorMessage(401, "backend message", null)
        )
        assertEquals(
            "You do not have permission to do this, or your shop is not active.",
            OwnerStaffRules.serverErrorMessage(403, "", null)
        )
        assertEquals(
            "This account is not linked to a shop.",
            OwnerStaffRules.serverErrorMessage(403, "This account is not linked to a shop.", null)
        )
        assertEquals(
            "The shop status changed before this action completed. Refresh and try again.",
            OwnerStaffRules.serverErrorMessage(409, null, null)
        )
        assertEquals(
            "Only a pending invitation can be revoked.",
            OwnerStaffRules.serverErrorMessage(409, "Only a pending invitation can be revoked.", null)
        )
        assertEquals(
            "This shop is not active yet. Shop operations are currently blocked.",
            OwnerStaffRules.serverErrorMessage(403, null, "SHOP_NOT_ACTIVE")
        )
        assertEquals(
            "Shop suspended",
            OwnerStaffRules.serverErrorMessage(403, "Shop suspended", "SHOP_NOT_ACTIVE")
        )
        assertEquals(
            "Invalid field(s): email. Enter a valid email address.",
            OwnerStaffRules.serverErrorMessage(
                400,
                "Invalid field(s): email. Enter a valid email address.",
                null
            )
        )
        assertEquals(
            "Staff member was not found in this shop.",
            OwnerStaffRules.serverErrorMessage(404, "Staff member was not found in this shop.", null)
        )
        assertEquals(
            OwnerStaffRules.DEFAULT_ACTION_ERROR,
            OwnerStaffRules.serverErrorMessage(500, null, null)
        )
        assertEquals(
            "Backend detail",
            OwnerStaffRules.serverErrorMessage(500, "Backend detail", null, "Fallback")
        )

        val validationBody =
            """{"message":"Invalid field(s): email. Enter a valid email address."}"""
        assertEquals(
            "Invalid field(s): email. Enter a valid email address.",
            OwnerStaffRules.errorMessage(httpError(400, validationBody))
        )
        assertEquals(
            "Only a pending or expired invitation can be resent.",
            OwnerStaffRules.errorMessage(
                httpError(409, """{"message":"Only a pending or expired invitation can be resent."}""")
            )
        )
        assertEquals(
            "Shop suspended",
            OwnerStaffRules.errorMessage(
                httpError(403, """{"message":"Shop suspended","code":"SHOP_NOT_ACTIVE"}""")
            )
        )
        assertEquals(
            "This shop is not active yet. Shop operations are currently blocked.",
            OwnerStaffRules.errorMessage(httpError(403, """{"code":"SHOP_NOT_ACTIVE"}"""))
        )
        assertEquals(
            "Your sign-in session has expired or is invalid. Sign in again to continue.",
            OwnerStaffRules.errorMessage(httpError(401, """{"message":"expired"}"""))
        )
        assertEquals(
            OwnerStaffRules.DEFAULT_ACTION_ERROR,
            OwnerStaffRules.errorMessage(httpError(503, null))
        )
        assertEquals(
            "Staff fallback",
            OwnerStaffRules.errorMessage(httpError(503, null), "Staff fallback")
        )
    }

    @Test
    fun `fetch state transitions keep previous lists on failure and clear errors on retry`() {
        val initial = OwnerStaffUiState()
        assertTrue(initial.isLoading)
        assertNull(initial.staff)
        assertNull(initial.invitations)

        val loading = OwnerStaffStateRules.fetchStarted(initial, refreshing = false)
        assertTrue(loading.isLoading)
        assertFalse(loading.isRefreshing)
        assertNull(loading.errorMessage)

        val refreshing = OwnerStaffStateRules.fetchStarted(
            loading.copy(staff = listOf(member()), errorMessage = "old"),
            refreshing = true
        )
        assertFalse(refreshing.isLoading)
        assertTrue(refreshing.isRefreshing)
        assertNull(refreshing.errorMessage)
        assertEquals(1, refreshing.staff?.size)

        val staff = listOf(member())
        val invitations = listOf(invitation())
        val succeeded = OwnerStaffStateRules.fetchSucceeded(
            refreshing.copy(email = "draft@example.com"),
            staff,
            invitations
        )
        assertEquals(staff, succeeded.staff)
        assertEquals(invitations, succeeded.invitations)
        assertFalse(succeeded.isLoading)
        assertFalse(succeeded.isRefreshing)
        assertNull(succeeded.errorMessage)
        assertEquals("draft@example.com", succeeded.email)

        val failed = OwnerStaffStateRules.fetchFailed(
            succeeded.copy(isRefreshing = true),
            "Network down"
        )
        assertEquals(staff, failed.staff)
        assertEquals(invitations, failed.invitations)
        assertFalse(failed.isLoading)
        assertFalse(failed.isRefreshing)
        assertEquals("Network down", failed.errorMessage)

        val unauthorized = OwnerStaffStateRules.unauthorizedReset(
            succeeded.copy(isLoading = true, isRefreshing = true, isBusy = true, confirmTarget = null)
        )
        assertFalse(unauthorized.isLoading)
        assertFalse(unauthorized.isRefreshing)
        assertFalse(unauthorized.isBusy)
    }

    @Test
    fun `invite email and action state transitions mirror website behavior`() {
        val base = OwnerStaffUiState(email = "bad", emailError = "old error", errorMessage = "page error")
        val edited = OwnerStaffStateRules.emailChanged(base, "staff@example.com")
        assertEquals("staff@example.com", edited.email)
        assertNull(edited.emailError)

        val invalid = OwnerStaffStateRules.emailValidationFailed(
            edited.copy(email = ""),
            OwnerStaffRules.EMAIL_REQUIRED
        )
        assertEquals(OwnerStaffRules.EMAIL_REQUIRED, invalid.emailError)

        val started = OwnerStaffStateRules.inviteStarted(
            edited.copy(errorMessage = "old", emailError = "old")
        )
        assertTrue(started.isBusy)
        assertNull(started.errorMessage)
        assertNull(started.emailError)

        val link = StaffInvitationLinkDto(
            invitation = invitation(id = "inv-9", email = "new@example.com"),
            inviteLink = "https://app.example/accept-invitation?token=abc"
        )
        val existingLinks = mapOf("inv-1" to "https://app.example/accept-invitation?token=old")
        val successToast = toast(message = "created")
        val succeeded = OwnerStaffStateRules.inviteSucceeded(
            started.copy(inviteLinks = existingLinks, emailError = "x"),
            link,
            successToast
        )
        assertFalse(succeeded.isBusy)
        assertEquals("", succeeded.email)
        assertNull(succeeded.emailError)
        assertNull(succeeded.errorMessage)
        assertEquals(successToast, succeeded.toast)
        assertEquals(link.inviteLink, succeeded.inviteLinks["inv-9"])
        assertEquals(existingLinks["inv-1"], succeeded.inviteLinks["inv-1"])

        val failedToast = toast(OwnerStaffToastType.ERROR, "Invalid field(s): email.")
        val failed = OwnerStaffStateRules.inviteFailed(
            started.copy(email = "staff@example.com"),
            "Invalid field(s): email.",
            failedToast
        )
        assertFalse(failed.isBusy)
        assertEquals("staff@example.com", failed.email)
        assertEquals("Invalid field(s): email.", failed.errorMessage)
        assertEquals(failedToast, failed.toast)

        val cleared = OwnerStaffStateRules.emailChanged(failed, "other@example.com")
        assertNull(cleared.emailError)
        assertEquals("Invalid field(s): email.", cleared.errorMessage)
    }

    @Test
    fun `copy link resend and clipboard state transitions mirror website behavior`() {
        val base = OwnerStaffUiState(staff = listOf(member()))
        val started = OwnerStaffStateRules.resendStarted(base)
        assertTrue(started.isBusy)

        val successToast = toast(message = "copied")
        val resent = OwnerStaffStateRules.resendSucceeded(
            started.copy(inviteLinks = mapOf("a" to "link-a")),
            "inv-2",
            "link-b"
        )
        assertFalse(resent.isBusy)
        assertEquals("link-a", resent.inviteLinks["a"])
        assertEquals("link-b", resent.inviteLinks["inv-2"])
        assertNull(resent.errorMessage)

        val failedToast = toast(OwnerStaffToastType.ERROR, "Only a pending or expired invitation can be resent.")
        val failed = OwnerStaffStateRules.resendFailed(
            started,
            "Only a pending or expired invitation can be resent.",
            failedToast
        )
        assertFalse(failed.isBusy)
        assertEquals("Only a pending or expired invitation can be resent.", failed.errorMessage)
        assertEquals(failedToast, failed.toast)

        val updated = OwnerStaffStateRules.toastUpdated(resent, successToast)
        assertEquals(successToast, updated.toast)

        val wrongDismiss = OwnerStaffStateRules.toastDismissed(updated, 99L)
        assertSame(updated.toast, wrongDismiss.toast)
        val dismissed = OwnerStaffStateRules.toastDismissed(updated, successToast.id)
        assertNull(dismissed.toast)

        val kept = OwnerStaffStateRules.toastDismissed(updated, successToast.id)
        assertNull(kept.toast)
    }

    @Test
    fun `confirm dialog state transitions keep dialog open on failure and clear on success`() {
        val invitationRow = invitation()
        val revokeTarget = OwnerStaffStateRules.invitationConfirmTarget(invitationRow)
        assertEquals(OwnerStaffConfirmType.REVOKE, revokeTarget.type)
        assertEquals("inv-1", revokeTarget.id)
        assertEquals("staff@example.com", revokeTarget.email)
        assertNull(revokeTarget.name)

        val memberRow = member()
        val deactivateTarget = OwnerStaffStateRules.staffConfirmTarget(
            OwnerStaffConfirmType.DEACTIVATE,
            memberRow
        )
        assertEquals(OwnerStaffConfirmType.DEACTIVATE, deactivateTarget.type)
        assertEquals("staff-1", deactivateTarget.id)
        assertEquals("alice@example.com", deactivateTarget.email)
        assertEquals("Alice Cruz", deactivateTarget.name)

        val removeTarget = OwnerStaffStateRules.staffConfirmTarget(OwnerStaffConfirmType.REMOVE, memberRow)
        assertEquals(OwnerStaffConfirmType.REMOVE, removeTarget.type)

        val opened = OwnerStaffStateRules.confirmOpened(
            OwnerStaffUiState(errorMessage = "page error", confirmError = "old"),
            revokeTarget
        )
        assertEquals(revokeTarget, opened.confirmTarget)
        assertNull(opened.confirmError)

        val started = OwnerStaffStateRules.confirmStarted(
            opened.copy(errorMessage = "page error", confirmError = "old")
        )
        assertTrue(started.isBusy)
        assertNull(started.errorMessage)
        assertNull(started.confirmError)

        val errorToast = toast(OwnerStaffToastType.ERROR, "Only a pending invitation can be revoked.")
        val failed = OwnerStaffStateRules.confirmFailed(
            started,
            "Only a pending invitation can be revoked.",
            errorToast
        )
        assertFalse(failed.isBusy)
        assertEquals(revokeTarget, failed.confirmTarget)
        assertNull(failed.errorMessage)
        assertEquals("Only a pending invitation can be revoked.", failed.confirmError)
        assertEquals(errorToast, failed.toast)

        val dismissed = OwnerStaffStateRules.confirmDismissed(failed)
        assertNull(dismissed.confirmTarget)
        assertNull(dismissed.confirmError)

        val successToast = toast(message = "staff@example.com: invitation revoked.")
        val succeeded = OwnerStaffStateRules.confirmSucceeded(
            started.copy(errorMessage = "stale"),
            successToast
        )
        assertFalse(succeeded.isBusy)
        assertNull(succeeded.confirmTarget)
        assertNull(succeeded.confirmError)
        assertNull(succeeded.errorMessage)
        assertEquals(successToast, succeeded.toast)

        val reopened = OwnerStaffStateRules.confirmOpened(succeeded, removeTarget)
        assertEquals(removeTarget, reopened.confirmTarget)
    }

    @Test
    fun `invitation tab selection resets show more and show more expands`() {
        val expanded = OwnerStaffStateRules.showMore(
            OwnerStaffUiState(
                invitationTab = OwnerStaffInvitationTab.PENDING,
                showHistory = false
            )
        )
        assertTrue(expanded.showHistory)

        val switched = OwnerStaffStateRules.invitationTabSelected(
            expanded,
            OwnerStaffInvitationTab.HISTORY
        )
        assertEquals(OwnerStaffInvitationTab.HISTORY, switched.invitationTab)
        assertFalse(switched.showHistory)

        val pending = OwnerStaffStateRules.invitationTabSelected(switched, OwnerStaffInvitationTab.PENDING)
        assertEquals(OwnerStaffInvitationTab.PENDING, pending.invitationTab)
        assertFalse(pending.showHistory)

        val unknownTarget = OwnerStaffConfirmTarget(
            type = OwnerStaffConfirmType.DEACTIVATE,
            id = "staff-2",
            email = null,
            name = null
        )
        val target = OwnerStaffStateRules.staffConfirmTarget(
            OwnerStaffConfirmType.DEACTIVATE,
            member(id = "staff-2", name = null, email = null)
        )
        assertEquals(unknownTarget, target)
    }
}
