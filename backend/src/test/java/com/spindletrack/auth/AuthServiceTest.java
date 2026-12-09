package com.spindletrack.auth;

import com.spindletrack.security.FirebasePrincipal;
import com.spindletrack.security.FirebaseIdentity;

import com.spindletrack.common.model.UserAccount;
import com.spindletrack.common.dto.ProfileUpdateRequest;
import com.spindletrack.common.dto.ProfileResponse;
import com.spindletrack.common.repository.UserAccountRepository;
import com.spindletrack.common.service.AuthService;
import com.spindletrack.common.dto.AuthSessionResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {
    @Mock private UserAccountRepository users;

    @Test
    void configuredAdminEmailBootstrapsPlatformAdminOnFirstSession() {
        FirebaseIdentity identity = new FirebaseIdentity("admin-uid", "Admin@Example.com", "Platform Admin");
        UserAccount admin = account("admin-uid", "admin@example.com", "PLATFORM_ADMIN", null);
        when(users.findByFirebaseUid(identity.uid())).thenReturn(Optional.empty(), Optional.of(admin));
        when(users.findByEmail(identity.email())).thenReturn(Optional.empty());
        AuthSessionResponse response = new AuthService(users, " admin@example.com ").createOrLoadSession(identity);
        verify(users).insertFirebaseUser(identity.uid(), "Platform Admin", identity.email(), "PLATFORM_ADMIN");
        verify(users).setSessionClaims(identity.uid(), "PLATFORM_ADMIN", null);
        assertEquals("PLATFORM_ADMIN", response.role());
        assertEquals(null, response.shopId());
    }

    @Test
    void regularFirstSignInCreatesCustomerAccount() {
        FirebaseIdentity identity = new FirebaseIdentity("customer-uid", "customer@example.com", "New Customer");
        UserAccount customer = account("customer-uid", identity.email(), "CUSTOMER", null);
        when(users.findByFirebaseUid(identity.uid())).thenReturn(Optional.empty(), Optional.of(customer));
        when(users.findByEmail(identity.email())).thenReturn(Optional.empty());
        AuthSessionResponse response = new AuthService(users, "admin@example.com").createOrLoadSession(identity);
        verify(users).insertFirebaseUser(identity.uid(), "New Customer", identity.email(), "CUSTOMER");
        verify(users).setSessionClaims(identity.uid(), "CUSTOMER", null);
        assertEquals("CUSTOMER", response.role());
        assertEquals("user-9", response.userId());
    }

    @Test
    void ordinarySignInCannotClaimAnUnlinkedSeedAccount() {
        FirebaseIdentity identity = new FirebaseIdentity("new-uid", "sample@example.com", "Sample");
        when(users.findByFirebaseUid(identity.uid())).thenReturn(Optional.empty());
        when(users.findByEmail(identity.email())).thenReturn(Optional.of(
                new UserAccount("user-3", null, "Sample User", identity.email(), "CUSTOMER", true, "shop-1", "ACTIVE")));
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> new AuthService(users, "admin@example.com").createOrLoadSession(identity));
        assertEquals("Please use another account.", exception.getReason());
    }

    @Test
    void ownerAndStaffSessionsIncludeShopIdentity() {
        FirebaseIdentity identity = new FirebaseIdentity("owner-uid", "owner@example.com", "Shop Owner");
        UserAccount owner = new UserAccount("user-12", "owner-uid", "Shop Owner", identity.email(), "OWNER", true, "shop-44", "ACTIVE");
        when(users.findByFirebaseUid(identity.uid())).thenReturn(Optional.of(owner));
        when(users.findShopName("shop-44")).thenReturn(Optional.of("Bright Laundry"));
        AuthSessionResponse response = new AuthService(users, "").createOrLoadSession(identity);
        assertEquals("shop-44", response.shop().id());
        assertEquals("Bright Laundry", response.shop().name());
        assertEquals("ACTIVE", response.shop().status());
        verify(users).setSessionClaims(identity.uid(), "OWNER", "shop-44");
    }

    @Test
    void staffSessionIncludesItsAssignedShopIdentity() {
        FirebaseIdentity identity = new FirebaseIdentity("staff-uid", "staff@example.com", "Staff Member");
        UserAccount staff = new UserAccount("user-13", "staff-uid", "Staff Member", identity.email(), "STAFF", true, "shop-45", "ACTIVE");
        when(users.findByFirebaseUid(identity.uid())).thenReturn(Optional.of(staff));
        when(users.findShopName("shop-45")).thenReturn(Optional.of("Staff Shop"));
        AuthSessionResponse response = new AuthService(users, "").createOrLoadSession(identity);
        assertEquals("STAFF", response.role());
        verify(users).setSessionClaims(identity.uid(), "STAFF", "shop-45");
        assertEquals("shop-45", response.shop().id());
        assertEquals("Staff Shop", response.shop().name());
    }

    @Test
    void unverifiedEmailIsRejectedWithoutCreatingFirestoreUser() {
        FirebaseIdentity identity = new FirebaseIdentity("unverified-uid", "unverified@gmail.com", "Unverified", false);
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> new AuthService(users, "admin@example.com").createOrLoadSession(identity));
        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
        assertEquals("Please verify your email before signing in.", exception.getReason());
        verifyNoInteractions(users);
    }

    @Test
    void profileReadReturnsOnlySafeCurrentUserFields() {
        UserAccount account = new UserAccount("user-20", "uid-20", "Profile User", "profile@example.com",
                "CUSTOMER", true, null, null, "09171234567", "Cebu City", java.time.Instant.parse("2026-01-02T03:04:05Z"));
        when(users.findById("user-20")).thenReturn(Optional.of(account));
        ProfileResponse response = new AuthService(users, "").getProfile(
                new FirebasePrincipal("uid-20", account.email(), account.fullName(), "user-20", account.role(), null, null));
        assertEquals("Profile User", response.fullName());
        assertEquals("profile@example.com", response.email());
        assertEquals("09171234567", response.mobileNumber());
        assertEquals("Cebu City", response.address());
        assertEquals("CUSTOMER", response.role());
        assertEquals(java.time.Instant.parse("2026-01-02T03:04:05Z"), response.createdAt());
    }

    @Test
    void profileUpdateUsesAuthoritativeCurrentUserAndDoesNotAcceptEmail() {
        UserAccount current = new UserAccount("user-21", "uid-21", "Old Name", "old@example.com",
                "OWNER", true, "shop-21", "ACTIVE");
        UserAccount updated = new UserAccount("user-21", "uid-21", "New Name", "old@example.com",
                "OWNER", true, "shop-21", "ACTIVE", "09990001111", "New address", null);
        when(users.findById("user-21")).thenReturn(Optional.of(current));
        when(users.updateProfile("user-21", "New Name", "09990001111", "New address")).thenReturn(updated);
        ProfileResponse response = new AuthService(users, "").updateProfile(
                new FirebasePrincipal("uid-21", current.email(), current.fullName(), "user-21", current.role(), "shop-21", "ACTIVE"),
                new ProfileUpdateRequest("New Name", "09990001111", "New address"));
        verify(users).updateProfile("user-21", "New Name", "09990001111", "New address");
        assertEquals("old@example.com", response.email());
        assertEquals("New Name", response.fullName());
    }

    private static UserAccount account(String uid, String email, String role, String shopId) {
        return new UserAccount("user-9", uid, "Account", email, role, true, shopId, null);
    }
}
