package com.spindletrack.common.service;

import com.spindletrack.common.dto.AccountRequestCreateRequest;
import com.spindletrack.common.dto.AccountRequestView;
import com.spindletrack.common.model.UserAccount;
import com.spindletrack.common.repository.AccountRequestRepository;
import com.spindletrack.common.repository.AccountRequestRepository.AccountRequestRecord;
import com.spindletrack.common.repository.UserAccountRepository;
import com.spindletrack.security.FirebaseAdminTokenVerifier;
import com.spindletrack.security.FirebasePrincipal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class AccountRequestServiceTest {
    private final AccountRequestRepository requests = mock(AccountRequestRepository.class);
    private final UserAccountRepository users = mock(UserAccountRepository.class);
    private final FirebaseAdminTokenVerifier firebase = mock(FirebaseAdminTokenVerifier.class);
    private final SessionAccountCache cache = mock(SessionAccountCache.class);
    private final FirebaseStorageCleanup storage = mock(FirebaseStorageCleanup.class);
    private final AccountRequestService service = new AccountRequestService(requests, users, firebase, cache, storage);

    @Test
    void customerCanSubmitARequestAndReadItBack() {
        when(users.findById("user-1")).thenReturn(Optional.of(customer("CUSTOMER", null)));
        when(requests.submit(any(), anyString(), any()))
                .thenReturn(request("user-1", "DEACTIVATE", "PENDING", "uid-1", "deleted@example.com"));
        when(requests.find("user-1"))
                .thenReturn(Optional.of(request("user-1", "DEACTIVATE", "PENDING", "uid-1", "deleted@example.com")));

        AccountRequestView created = service.submit(customerPrincipal(), new AccountRequestCreateRequest("DEACTIVATE", null));

        assertEquals("PENDING", created.status());
        assertEquals("DEACTIVATE", created.type());
        assertEquals("PENDING", service.mine(customerPrincipal()).status());
    }

    @Test
    void mineReturnsNullWithoutARequest() {
        when(requests.find("user-1")).thenReturn(Optional.empty());
        assertEquals(null, service.mine(customerPrincipal()));
    }

    @Test
    void deactivationDisablesTheAuthUserAndEvictsTheSessionCache() {
        when(requests.find("user-1"))
                .thenReturn(Optional.of(request("user-1", "DEACTIVATE", "PENDING", "uid-1", "deleted@example.com")));
        when(requests.decideDeactivation("user-1", "admin-user"))
                .thenReturn(request("user-1", "DEACTIVATE", "APPROVED", "uid-1", "deleted@example.com"));

        AccountRequestView decided = service.approve("user-1", adminPrincipal());

        assertEquals("APPROVED", decided.status());
        verify(firebase).setUserDisabled("uid-1", true);
        verify(cache).invalidate("uid-1");
    }

    @Test
    void deletionRunsTheDocumentedStepsInOrder() {
        UserAccount staff = customer("STAFF", "shop-9");
        when(requests.find("user-1"))
                .thenReturn(Optional.of(request("user-1", "DELETE", "PENDING", "uid-1", "deleted@example.com")));
        when(users.findById("user-1")).thenReturn(Optional.of(staff));
        when(requests.ownerHasActiveShop(staff)).thenReturn(false);
        when(requests.releaseStaff("user-1")).thenReturn("uid-1");
        when(requests.markDeletionComplete("user-1", "admin-user", null))
                .thenReturn(request("user-1", "DELETE", "APPROVED", "uid-1", "deleted@example.com"));

        AccountRequestView decided = service.approve("user-1", adminPrincipal());

        assertEquals("APPROVED", decided.status());
        InOrder order = inOrder(requests, firebase, users, storage, cache);
        order.verify(requests).releaseStaff("user-1");
        order.verify(firebase).setSessionClaims("uid-1", "CUSTOMER", null);
        order.verify(requests).anonymizeOrders("user-1");
        order.verify(firebase).deleteAuthUser("uid-1");
        order.verify(users).deleteIdentityLookups("uid-1", "deleted@example.com");
        order.verify(requests).purgeAccountRecords("user-1", "uid-1", "deleted@example.com");
        order.verify(firebase).deletePresenceNodes("uid-1");
        order.verify(storage).deleteProfilePhoto("uid-1");
        order.verify(cache).invalidate("uid-1");
        order.verify(requests).markDeletionComplete("user-1", "admin-user", null);
    }

    @Test
    void adminsCannotDeleteThemselves() {
        when(requests.find("admin-user"))
                .thenReturn(Optional.of(request("admin-user", "DELETE", "PENDING", "admin-uid", "admin@example.com")));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.approve("admin-user", adminPrincipal()));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verifyNoInteractions(firebase, users);
        verify(requests, never()).anonymizeOrders(anyString());
    }

    @Test
    void theLastPlatformAdministratorCannotBeDeleted() {
        UserAccount lastAdmin = new UserAccount("user-1", "uid-1", "Admin", "admin@example.com",
                "PLATFORM_ADMIN", true, null, null);
        when(requests.find("user-1"))
                .thenReturn(Optional.of(request("user-1", "DELETE", "PENDING", "uid-1", "admin@example.com")));
        when(users.findById("user-1")).thenReturn(Optional.of(lastAdmin));
        when(requests.isLastActiveAdmin("PLATFORM_ADMIN")).thenReturn(true);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.approve("user-1", adminPrincipal()));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        verify(firebase, never()).deleteAuthUser(anyString());
    }

    @Test
    void anOwnerWithAnActiveShopCannotBeDeleted() {
        UserAccount owner = new UserAccount("user-1", "uid-1", "Owner", "owner@example.com",
                "OWNER", true, "shop-1", "ACTIVE");
        when(requests.find("user-1"))
                .thenReturn(Optional.of(request("user-1", "DELETE", "PENDING", "uid-1", "owner@example.com")));
        when(users.findById("user-1")).thenReturn(Optional.of(owner));
        when(requests.ownerHasActiveShop(owner)).thenReturn(true);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.approve("user-1", adminPrincipal()));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        verify(requests, never()).anonymizeOrders(anyString());
    }

    @Test
    void aFailedStepIsRecordedAndStaysSafeToRetry() {
        UserAccount account = customer("CUSTOMER", null);
        when(requests.find("user-1"))
                .thenReturn(Optional.of(request("user-1", "DELETE", "PENDING", "uid-1", "deleted@example.com")));
        when(users.findById("user-1")).thenReturn(Optional.of(account));
        when(requests.anonymizeOrders("user-1")).thenThrow(new IllegalStateException("Firestore down"));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.approve("user-1", adminPrincipal()));

        assertEquals(HttpStatus.BAD_GATEWAY, error.getStatusCode());
        verify(requests).recordFailure(anyString(), anyString());
        verify(firebase, never()).deleteAuthUser(anyString());
        verify(requests, never()).markDeletionComplete(anyString(), anyString(), any());
    }

    @Test
    void cleanupWarningsDoNotBlockCompletion() {
        UserAccount account = customer("CUSTOMER", null);
        when(requests.find("user-1"))
                .thenReturn(Optional.of(request("user-1", "DELETE", "PENDING", "uid-1", "deleted@example.com")));
        when(users.findById("user-1")).thenReturn(Optional.of(account));
        when(requests.markDeletionComplete("user-1", "admin-user", "Skipped cleanup for: presence node."))
                .thenReturn(request("user-1", "DELETE", "APPROVED", "uid-1", "deleted@example.com"));
        doThrow(new IllegalStateException("No Realtime Database")).when(firebase).deletePresenceNodes("uid-1");

        service.approve("user-1", adminPrincipal());

        verify(requests).markDeletionComplete("user-1", "admin-user", "Skipped cleanup for: presence node.");
        verify(storage).deleteProfilePhoto("uid-1");
    }

    @Test
    void rejectionPassesATrimmedReasonAndReactivationReEnablesTheAuthUser() {
        when(requests.decideReject("user-1", "admin-user", null))
                .thenReturn(request("user-1", "DELETE", "REJECTED", "uid-1", "deleted@example.com"));
        service.reject("user-1", adminPrincipal(), "   ");
        verify(requests).decideReject("user-1", "admin-user", null);

        when(users.findById("user-1")).thenReturn(Optional.of(new UserAccount("user-1", "uid-1", "Deleted User",
                "deleted@example.com", "CUSTOMER", false, null, null)));
        service.reactivate("user-1", adminPrincipal());
        verify(firebase).setUserDisabled("uid-1", false);
        verify(requests).reactivate("user-1", "admin-user");
        verify(cache).invalidate("uid-1");
    }

    @Test
    void nonAdministratorsCannotReviewRequests() {
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.pending(customerPrincipal()));
        assertEquals(HttpStatus.FORBIDDEN, error.getStatusCode());
        verifyNoInteractions(requests);
    }

    private static FirebasePrincipal customerPrincipal() {
        return new FirebasePrincipal("uid-1", "deleted@example.com", "Deleted User", "user-1", "CUSTOMER",
                null, null);
    }

    private static FirebasePrincipal adminPrincipal() {
        return new FirebasePrincipal("admin-uid", "admin@example.com", "Admin", "admin-user", "PLATFORM_ADMIN",
                null, null);
    }

    private static UserAccount customer(String role, String shopId) {
        return new UserAccount("user-1", "uid-1", "Deleted User", "deleted@example.com", role, true, shopId, null);
    }

    private static AccountRequestRecord request(String userId, String type, String status, String uid, String email) {
        return new AccountRequestRecord(userId, type, status, "reason", null, "Deleted User", email,
                "CUSTOMER", uid, null, null, null);
    }
}
