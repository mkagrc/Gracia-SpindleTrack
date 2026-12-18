package com.example.spindletrack_android

import com.example.spindletrack_android.data.api.InboxInvitationDto
import com.example.spindletrack_android.data.invitations.InboxInvitationAction
import com.example.spindletrack_android.data.invitations.InvitationRules
import com.example.spindletrack_android.ui.invitations.AcceptInvitationStateRules
import com.example.spindletrack_android.ui.invitations.AcceptInvitationUiState
import com.example.spindletrack_android.ui.invitations.CustomerInvitationsStateRules
import com.example.spindletrack_android.ui.invitations.CustomerInvitationsToast
import com.example.spindletrack_android.ui.invitations.CustomerInvitationsToastType
import com.example.spindletrack_android.ui.invitations.CustomerInvitationsUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class InvitationStateRulesTest {

    private val invitation = InboxInvitationDto(
        invitationId = "inv-1",
        shopName = "Acme Wash",
        invitedAt = "2026-12-01T10:00:00Z",
        expiresAt = "2026-12-08T10:00:00Z"
    )

    @Test
    fun `accept invitation token sync only clears state when token changes`() {
        val failed = AcceptInvitationUiState(
            token = "token-a",
            isBusy = false,
            errorMessage = "expired",
            isWaitingBusy = false,
            waitingError = "verify",
            waitingNotice = "sent"
        )
        assertSame(failed, AcceptInvitationStateRules.tokenSynced(failed, "token-a"))

        val synced = AcceptInvitationStateRules.tokenSynced(failed, "token-b")
        assertEquals("token-b", synced.token)
        assertNull(synced.errorMessage)
        assertNull(synced.waitingError)
        assertNull(synced.waitingNotice)
    }

    @Test
    fun `accept invitation transitions cover accept waiting and unauthorized reset`() {
        val started = AcceptInvitationStateRules.acceptStarted(AcceptInvitationUiState(errorMessage = "old"))
        assertTrue(started.isBusy)
        assertNull(started.errorMessage)

        val failed = AcceptInvitationStateRules.acceptFailed(started, "bad token")
        assertFalse(failed.isBusy)
        assertEquals("bad token", failed.errorMessage)

        val succeeded = AcceptInvitationStateRules.acceptSucceeded(failed)
        assertFalse(succeeded.isBusy)
        assertNull(succeeded.errorMessage)

        val waiting = AcceptInvitationStateRules.waitingStarted(
            AcceptInvitationUiState(waitingError = "old", waitingNotice = "old notice")
        )
        assertTrue(waiting.isWaitingBusy)
        assertNull(waiting.waitingError)
        assertNull(waiting.waitingNotice)

        val resent = AcceptInvitationStateRules.waitingResendSucceeded(waiting)
        assertFalse(resent.isWaitingBusy)
        assertNull(resent.waitingError)
        assertEquals(InvitationRules.WAITING_RESEND_NOTICE, resent.waitingNotice)

        val waitingFailed = AcceptInvitationStateRules.waitingFailed(resent, "still waiting")
        assertFalse(waitingFailed.isWaitingBusy)
        assertEquals("still waiting", waitingFailed.waitingError)
        assertNull(waitingFailed.waitingNotice)

        val checked = AcceptInvitationStateRules.waitingCheckSucceeded(waitingFailed)
        assertFalse(checked.isWaitingBusy)
        assertNull(checked.waitingError)
        assertNull(checked.waitingNotice)

        val reset = AcceptInvitationStateRules.unauthorizedReset(
            AcceptInvitationUiState(isBusy = true, isWaitingBusy = true, errorMessage = "keep", token = "t")
        )
        assertFalse(reset.isBusy)
        assertFalse(reset.isWaitingBusy)
        assertEquals("keep", reset.errorMessage)
        assertEquals("t", reset.token)
    }

    @Test
    fun `customer invitation fetch transitions cover initial refresh success and failure`() {
        val initial = CustomerInvitationsStateRules.fetchStarted(
            CustomerInvitationsUiState(errorMessage = "old"),
            refreshing = false
        )
        assertTrue(initial.isLoading)
        assertFalse(initial.isRefreshing)
        assertNull(initial.errorMessage)

        val refresh = CustomerInvitationsStateRules.fetchStarted(
            CustomerInvitationsUiState(invitations = listOf(invitation)),
            refreshing = true
        )
        assertFalse(refresh.isLoading)
        assertTrue(refresh.isRefreshing)
        assertEquals(listOf(invitation), refresh.invitations)

        val succeeded = CustomerInvitationsStateRules.fetchSucceeded(refresh, listOf(invitation))
        assertFalse(succeeded.isLoading)
        assertFalse(succeeded.isRefreshing)
        assertNull(succeeded.errorMessage)
        assertEquals(listOf(invitation), succeeded.invitations)

        val failed = CustomerInvitationsStateRules.fetchFailed(succeeded, "network")
        assertFalse(failed.isLoading)
        assertFalse(failed.isRefreshing)
        assertEquals("network", failed.errorMessage)
        assertEquals(listOf(invitation), failed.invitations)
    }

    @Test
    fun `customer invitation confirm and action transitions keep or clear dialog state`() {
        val opened = CustomerInvitationsStateRules.confirmOpened(
            CustomerInvitationsUiState(confirmError = "old"),
            InboxInvitationAction.DECLINE,
            invitation
        )
        assertEquals(invitation, opened.confirmTarget)
        assertEquals(InboxInvitationAction.DECLINE, opened.confirmAction)
        assertNull(opened.confirmError)

        val dismissed = CustomerInvitationsStateRules.confirmDismissed(opened)
        assertNull(dismissed.confirmTarget)
        assertNull(dismissed.confirmAction)
        assertNull(dismissed.confirmError)

        val started = CustomerInvitationsStateRules.actionStarted(opened)
        assertTrue(started.isBusy)
        assertEquals(invitation, started.confirmTarget)

        val toast = CustomerInvitationsToast(
            type = CustomerInvitationsToastType.ERROR,
            message = "failed",
            id = 1L
        )
        val failed = CustomerInvitationsStateRules.actionFailed(started, "failed", toast)
        assertFalse(failed.isBusy)
        assertEquals("failed", failed.confirmError)
        assertEquals(invitation, failed.confirmTarget)
        assertEquals(toast, failed.toast)

        val accepted = CustomerInvitationsStateRules.acceptSucceeded(failed)
        assertFalse(accepted.isBusy)
        assertNull(accepted.confirmTarget)
        assertNull(accepted.confirmAction)
        assertNull(accepted.confirmError)
        assertNull(accepted.errorMessage)

        val successToast = CustomerInvitationsToast(
            type = CustomerInvitationsToastType.SUCCESS,
            message = "declined",
            id = 2L
        )
        val declined = CustomerInvitationsStateRules.declineSucceeded(started, successToast)
        assertFalse(declined.isBusy)
        assertNull(declined.confirmTarget)
        assertNull(declined.confirmAction)
        assertNull(declined.confirmError)
        assertEquals(successToast, declined.toast)
    }

    @Test
    fun `toast dismissal only clears the matching toast and unauthorized clears dialog state`() {
        val toast = CustomerInvitationsToast(
            type = CustomerInvitationsToastType.SUCCESS,
            message = "done",
            id = 5L
        )
        val withToast = CustomerInvitationsUiState(toast = toast)
        assertSame(withToast, CustomerInvitationsStateRules.toastDismissed(withToast, 4L))
        assertNull(CustomerInvitationsStateRules.toastDismissed(withToast, 5L).toast)

        val reset = CustomerInvitationsStateRules.unauthorizedReset(
            CustomerInvitationsUiState(
                invitations = listOf(invitation),
                isLoading = true,
                isRefreshing = true,
                isBusy = true,
                confirmTarget = invitation,
                confirmAction = InboxInvitationAction.ACCEPT,
                confirmError = "error",
                errorMessage = "keep",
                toast = toast
            )
        )
        assertFalse(reset.isLoading)
        assertFalse(reset.isRefreshing)
        assertFalse(reset.isBusy)
        assertNull(reset.confirmTarget)
        assertNull(reset.confirmAction)
        assertNull(reset.confirmError)
        assertEquals(listOf(invitation), reset.invitations)
        assertEquals("keep", reset.errorMessage)
        assertEquals(toast, reset.toast)
    }

    @Test
    fun `computed inbox state reflects pending count and empty redirect rules`() {
        val loading = CustomerInvitationsUiState()
        assertFalse(loading.shouldRedirectEmpty)
        assertEquals(0, loading.pendingCount)

        val empty = CustomerInvitationsStateRules.fetchSucceeded(loading, emptyList())
        assertTrue(empty.shouldRedirectEmpty)
        assertEquals(0, empty.pendingCount)

        val populated = CustomerInvitationsStateRules.fetchSucceeded(loading, listOf(invitation))
        assertFalse(populated.shouldRedirectEmpty)
        assertEquals(1, populated.pendingCount)
    }
}
