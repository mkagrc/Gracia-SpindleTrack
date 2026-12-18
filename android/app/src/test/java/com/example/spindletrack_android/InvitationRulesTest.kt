package com.example.spindletrack_android

import com.example.spindletrack_android.data.api.InboxInvitationDto
import com.example.spindletrack_android.data.invitations.InboxInvitationAction
import com.example.spindletrack_android.data.invitations.InvitationConfirmCopy
import com.example.spindletrack_android.data.invitations.InvitationRules
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

class InvitationRulesTest {

    @Test
    fun `deep link parser accepts production invitation links and preserves token query`() {
        val simple = InvitationRules.parseDeepLink(
            "https://spindletrack.app/accept-invitation?token=abc123"
        )
        assertEquals("abc123", simple?.token)
        assertEquals("/accept-invitation?token=abc123", simple?.returnPath)

        val decoded = InvitationRules.parseDeepLink(
            "https://SPINDLETRACK.APP/accept-invitation?token=a%2Bb+c&utm=mail"
        )
        assertEquals("a+b c", decoded?.token)
        assertEquals("/accept-invitation?token=a%2Bb+c&utm=mail", decoded?.returnPath)

        val duplicate = InvitationRules.parseDeepLink(
            "https://spindletrack.app/accept-invitation?token=first&token=second"
        )
        assertEquals("first", duplicate?.token)

        val explicitPort = InvitationRules.parseDeepLink(
            "https://spindletrack.app:443/accept-invitation?token=port"
        )
        assertEquals("port", explicitPort?.token)

        val missingToken = InvitationRules.parseDeepLink(
            "https://spindletrack.app/accept-invitation?foo=bar"
        )
        assertEquals("", missingToken?.token)
        assertEquals("/accept-invitation", missingToken?.returnPath)
    }

    @Test
    fun `deep link parser rejects untrusted hosts schemes paths and malformed links`() {
        assertNull(InvitationRules.parseDeepLink(null))
        assertNull(InvitationRules.parseDeepLink(""))
        assertNull(InvitationRules.parseDeepLink("not a url"))
        assertNull(InvitationRules.parseDeepLink("http://spindletrack.app/accept-invitation?token=x"))
        assertNull(InvitationRules.parseDeepLink("https://evil.example/accept-invitation?token=x"))
        assertNull(InvitationRules.parseDeepLink("https://spindletrack.app.evil.example/accept-invitation?token=x"))
        assertNull(InvitationRules.parseDeepLink("https://spindletrack.app:8443/accept-invitation?token=x"))
        assertNull(InvitationRules.parseDeepLink("https://user@spindletrack.app/accept-invitation?token=x"))
        assertNull(InvitationRules.parseDeepLink("https://spindletrack.app/accept-invitation/extra?token=x"))
        assertNull(InvitationRules.parseDeepLink("https://spindletrack.app/accept-invitation/"))
        assertNull(InvitationRules.parseDeepLink("https://spindletrack.app/customer/invitations?token=x"))
    }

    @Test
    fun `invitation path only keeps the query when a token parameter exists`() {
        assertEquals(
            "/accept-invitation?token=XYZ",
            InvitationRules.invitationPath("/accept-invitation", "token=XYZ")
        )
        assertEquals(
            "/accept-invitation?utm=mail&token=XYZ",
            InvitationRules.invitationPath("/accept-invitation", "utm=mail&token=XYZ")
        )
        assertEquals(
            "/accept-invitation",
            InvitationRules.invitationPath("/accept-invitation", "utm=mail")
        )
        assertEquals(
            "/accept-invitation",
            InvitationRules.invitationPath("/accept-invitation", null)
        )
        assertEquals("", InvitationRules.invitationPath("/other", "token=XYZ"))
    }

    @Test
    fun `validated return targets keep safe invitation paths and reject hostile values`() {
        assertEquals(
            "/accept-invitation?token=XYZ#section",
            InvitationRules.validatedReturnTarget("/accept-invitation?token=XYZ#section")
        )
        assertEquals(
            "/accept-invitation",
            InvitationRules.validatedReturnTarget("/accept-invitation")
        )
        assertNull(InvitationRules.validatedReturnTarget(null))
        assertNull(InvitationRules.validatedReturnTarget(""))
        assertNull(InvitationRules.validatedReturnTarget("/customer/orders"))
        assertNull(InvitationRules.validatedReturnTarget("//evil.example/accept-invitation"))
        assertNull(InvitationRules.validatedReturnTarget("/accept-invitation\\@evil.example"))
        assertNull(InvitationRules.validatedReturnTarget("/accept-invitation/other"))
        assertNull(InvitationRules.validatedReturnTarget("/accept-invitation\nSet-Cookie: x"))

        assertEquals(
            "XYZ",
            InvitationRules.tokenFromReturnPath("/accept-invitation?token=XYZ")
        )
        assertEquals(
            "",
            InvitationRules.tokenFromReturnPath("//evil.example/accept-invitation?token=XYZ")
        )
        assertEquals("", InvitationRules.tokenFromReturnPath(null))
    }

    @Test
    fun `post auth destination prefers stored invitation then safe fallback then role home`() {
        assertEquals(
            "/accept-invitation?token=XYZ",
            InvitationRules.postAuthDestination(
                role = "CUSTOMER",
                fallback = "/customer/orders",
                storedReturn = "/accept-invitation?token=XYZ"
            )
        )
        assertEquals(
            "/customer/orders",
            InvitationRules.postAuthDestination(
                role = "CUSTOMER",
                fallback = "/customer/orders",
                storedReturn = "//evil.example/accept-invitation"
            )
        )
        assertEquals(
            "/customer/orders",
            InvitationRules.postAuthDestination(
                role = "CUSTOMER",
                fallback = "//evil.example",
                storedReturn = null
            )
        )
        assertEquals(
            "/staff",
            InvitationRules.postAuthDestination(role = "STAFF", fallback = "", storedReturn = null)
        )
        assertEquals(
            "/owner",
            InvitationRules.postAuthDestination(role = "OWNER", fallback = null, storedReturn = null)
        )
        assertEquals(
            "/admin/shops",
            InvitationRules.postAuthDestination(
                role = "PLATFORM_ADMIN",
                fallback = null,
                storedReturn = null
            )
        )
        assertEquals(
            "/customer/orders",
            InvitationRules.postAuthDestination(
                role = "customer",
                fallback = null,
                storedReturn = null
            )
        )
        assertEquals(
            "/",
            InvitationRules.postAuthDestination(role = null, fallback = null, storedReturn = null)
        )
    }

    @Test
    fun `invitation error mapping matches website ordered messages`() {
        assertEquals(
            "This invitation was sent to a different email address. Sign in with the invited email; the invited address is not displayed here.",
            InvitationRules.invitationErrorMessage("Invitation was sent to a different email address.")
        )
        assertEquals(
            "This invitation was sent to a different email address. Sign in with the invited email; the invited address is not displayed here.",
            InvitationRules.invitationErrorMessage("The account does not match.")
        )
        assertEquals(
            "Verify your email address before accepting this invitation, then sign in again.",
            InvitationRules.invitationErrorMessage("Please verify your email first.")
        )
        assertEquals(
            "This invitation has expired. Ask the shop owner to send a new invitation.",
            InvitationRules.invitationErrorMessage("Invitation expired.")
        )
        assertEquals(
            "This invitation was revoked or is no longer available. Ask the shop owner for a new link.",
            InvitationRules.invitationErrorMessage("Invitation was revoked.")
        )
        assertEquals(
            "This invitation was revoked or is no longer available. Ask the shop owner for a new link.",
            InvitationRules.invitationErrorMessage("This invitation is no longer available.")
        )
        assertEquals(
            "This invitation has already been used.",
            InvitationRules.invitationErrorMessage("This invitation has already been used.")
        )
        assertEquals(
            "This invitation has already been used.",
            InvitationRules.invitationErrorMessage("Invitation already accepted.")
        )
        assertEquals(
            "This account is an owner, admin, or is already assigned to another shop and cannot accept this invitation.",
            InvitationRules.invitationErrorMessage("You cannot join another shop.")
        )
        assertEquals(
            "This account is an owner, admin, or is already assigned to another shop and cannot accept this invitation.",
            InvitationRules.invitationErrorMessage("Only an unassigned customer can accept.")
        )
        assertEquals(
            "This invitation link is invalid or no longer current. Ask the shop owner for a new link.",
            InvitationRules.invitationErrorMessage("Invitation link is invalid or no longer current.")
        )
        assertEquals(
            "Unexpected failure.",
            InvitationRules.invitationErrorMessage("Unexpected failure.")
        )
    }

    @Test
    fun `invitation error maps http and io failures`() {
        assertEquals(
            "This invitation has expired. Ask the shop owner to send a new invitation.",
            InvitationRules.invitationError(httpException(400, """{"message":"Invitation expired."}"""))
        )
        assertEquals(
            "The invitation could not be accepted.",
            InvitationRules.invitationError(httpException(400, ""))
        )
        assertEquals(
            "The invitation could not be accepted.",
            InvitationRules.invitationError(IOException())
        )
        assertEquals(
            "offline network failure",
            InvitationRules.invitationError(IOException("offline network failure"))
        )
    }

    @Test
    fun `server error mapping handles inactive shop and http statuses`() {
        assertEquals(
            "This shop is not active yet. Shop operations are currently blocked.",
            InvitationRules.serverErrorMessage(403, null, "SHOP_NOT_ACTIVE")
        )
        assertEquals(
            "Shop pending review.",
            InvitationRules.serverErrorMessage(403, "Shop pending review.", "SHOP_NOT_ACTIVE")
        )
        assertEquals(
            InvitationRules.SESSION_EXPIRED_ERROR,
            InvitationRules.serverErrorMessage(401, "Token expired.", null)
        )
        assertEquals(
            "You do not have permission to do this, or your shop is not active.",
            InvitationRules.serverErrorMessage(403, null, null)
        )
        assertEquals(
            "Shop closed.",
            InvitationRules.serverErrorMessage(403, "Shop closed.", null)
        )
        assertEquals(
            "The shop status changed before this action completed. Refresh and try again.",
            InvitationRules.serverErrorMessage(409, "", null)
        )
        assertEquals(
            "Shop suspended.",
            InvitationRules.serverErrorMessage(409, "Shop suspended.", null)
        )
        assertEquals(
            "Server failure.",
            InvitationRules.serverErrorMessage(500, "Server failure.", null, "custom")
        )
        assertEquals(
            "custom",
            InvitationRules.serverErrorMessage(500, null, null, "custom")
        )
        assertEquals(
            InvitationRules.DEFAULT_ACTION_ERROR,
            InvitationRules.serverErrorMessage(500, null, null)
        )
    }

    @Test
    fun `api error message reads backend message and falls back for non http errors`() {
        assertEquals(
            "Invitation expired.",
            InvitationRules.apiErrorMessage(httpException(400, """{"message":"Invitation expired."}"""))
        )
        assertEquals(
            "custom fallback",
            InvitationRules.apiErrorMessage(IOException(), "custom fallback")
        )
        assertEquals(
            "offline",
            InvitationRules.apiErrorMessage(IOException("offline"))
        )
    }

    @Test
    fun `inbox copy confirm dialogs and helpers match website`() {
        assertEquals("You joined Acme Wash as staff.", InvitationRules.joinedAsStaffMessage("Acme Wash"))
        assertEquals("You joined the shop as staff.", InvitationRules.joinedAsStaffMessage(null))
        assertEquals("You joined the shop as staff.", InvitationRules.joinedAsStaffMessage("  "))

        assertEquals(
            "Welcome to Acme Wash as staff.",
            InvitationRules.inboxAcceptedMessage("Acme Wash", "Fallback")
        )
        assertEquals(
            "Welcome to Fallback as staff.",
            InvitationRules.inboxAcceptedMessage(null, "Fallback")
        )
        assertEquals(
            "Welcome to the shop as staff.",
            InvitationRules.inboxAcceptedMessage("", " ")
        )
        assertEquals("Invitation to Acme Wash declined.", InvitationRules.declinedMessage("Acme Wash"))
        assertEquals(
            "The invitation could not be accepted.",
            InvitationRules.inboxActionErrorFallback(InboxInvitationAction.ACCEPT)
        )
        assertEquals(
            "The invitation could not be declineed.",
            InvitationRules.inboxActionErrorFallback(InboxInvitationAction.DECLINE)
        )

        assertEquals(
            InvitationConfirmCopy(
                title = "Accept shop invitation?",
                message = "Join \u201CAcme Wash\u201D? Your account will become staff for this shop.",
                confirmLabel = "Accept invitation",
                danger = false
            ),
            InvitationRules.confirmCopy(InboxInvitationAction.ACCEPT, "Acme Wash")
        )
        assertEquals(
            InvitationConfirmCopy(
                title = "Decline shop invitation?",
                message = "Decline the invitation to \u201CAcme Wash\u201D? The invitation will be removed from your pending inbox.",
                confirmLabel = "Decline invitation",
                danger = true
            ),
            InvitationRules.confirmCopy(InboxInvitationAction.DECLINE, "Acme Wash")
        )
    }

    @Test
    fun `inbox dates empty redirect and badge rules match website`() {
        val invitation = InboxInvitationDto(
            invitationId = "inv-1",
            shopName = "Acme Wash",
            invitedAt = null,
            expiresAt = ""
        )
        assertEquals("Not recorded", InvitationRules.formatDateTimeOrNotRecorded(null))
        assertEquals("Not recorded", InvitationRules.formatDateTimeOrNotRecorded(""))
        assertEquals(
            "Invited Not recorded \u00B7 Expires Not recorded",
            InvitationRules.invitationSecondaryLine(invitation)
        )

        assertFalse(InvitationRules.hasPendingInvitations(null))
        assertFalse(InvitationRules.hasPendingInvitations(emptyList()))
        assertTrue(InvitationRules.hasPendingInvitations(listOf(invitation)))

        assertFalse(
            InvitationRules.shouldRedirectEmptyInbox(
                isLoading = true,
                errorMessage = null,
                invitations = emptyList()
            )
        )
        assertFalse(
            InvitationRules.shouldRedirectEmptyInbox(
                isLoading = false,
                errorMessage = "error",
                invitations = emptyList()
            )
        )
        assertFalse(
            InvitationRules.shouldRedirectEmptyInbox(
                isLoading = false,
                errorMessage = null,
                invitations = null
            )
        )
        assertFalse(
            InvitationRules.shouldRedirectEmptyInbox(
                isLoading = false,
                errorMessage = null,
                invitations = listOf(invitation)
            )
        )
        assertTrue(
            InvitationRules.shouldRedirectEmptyInbox(
                isLoading = false,
                errorMessage = null,
                invitations = emptyList()
            )
        )

        assertEquals("0", InvitationRules.badgeLabel(-1))
        assertEquals("0", InvitationRules.badgeLabel(0))
        assertEquals("9", InvitationRules.badgeLabel(9))
        assertEquals("9+", InvitationRules.badgeLabel(10))
        assertEquals("9+", InvitationRules.badgeLabel(42))
    }

    private fun httpException(code: Int, body: String): HttpException {
        val responseBody = body.toResponseBody("application/json".toMediaType())
        return HttpException(Response.error<String>(code, responseBody))
    }
}
