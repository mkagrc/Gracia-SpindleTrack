package com.spindletrack.common.service;

import com.spindletrack.security.FirebasePrincipal;
import com.spindletrack.security.FirebaseIdentity;

import com.spindletrack.common.model.UserAccount;
import com.spindletrack.common.dto.ProfileUpdateRequest;
import com.spindletrack.common.dto.ProfilePhotoRequest;
import com.spindletrack.common.dto.ProfileResponse;
import com.spindletrack.common.repository.UserAccountRepository;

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
        when(users.updateProfile("user-21", "New Name", "09990001111", "New address", 10.3157, 123.8854))
                .thenReturn(updated);
        ProfileResponse response = new AuthService(users, "").updateProfile(
                new FirebasePrincipal("uid-21", current.email(), current.fullName(), "user-21", current.role(), "shop-21", "ACTIVE"),
                new ProfileUpdateRequest("New Name", "+63 999 000 1111", "New address", 10.3157, 123.8854));
        verify(users).updateProfile("user-21", "New Name", "09990001111", "New address", 10.3157, 123.8854);
        assertEquals("old@example.com", response.email());
        assertEquals("New Name", response.fullName());
    }

    @Test
    void profileUpdateNormalizesPhilippineMobileNumber() {
        UserAccount current = new UserAccount("user-22", "uid-22", "Phone User", "phone@example.com",
                "CUSTOMER", true, null, null);
        UserAccount updated = new UserAccount("user-22", "uid-22", "Phone User", "phone@example.com",
                "CUSTOMER", true, null, null, "09171234567", "Cebu City", null);
        when(users.findById("user-22")).thenReturn(Optional.of(current));
        when(users.updateProfile("user-22", "Phone User", "09171234567", "Cebu City", null, null))
                .thenReturn(updated);
        ProfileResponse response = new AuthService(users, "").updateProfile(
                new FirebasePrincipal("uid-22", current.email(), current.fullName(), "user-22", current.role(), null, null),
                new ProfileUpdateRequest("Phone User", "0917-123-4567", "Cebu City"));
        assertEquals("09171234567", response.mobileNumber());
        assertEquals("Cebu City", response.address());
    }

    @Test
    void profileUpdateRejectsInvalidMobileNumber() {
        UserAccount current = new UserAccount("user-23", "uid-23", "Phone User", "phone@example.com",
                "CUSTOMER", true, null, null);
        when(users.findById("user-23")).thenReturn(Optional.of(current));
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> new AuthService(users, "").updateProfile(
                        new FirebasePrincipal("uid-23", current.email(), current.fullName(), "user-23", current.role(), null, null),
                        new ProfileUpdateRequest("Phone User", "12345", "Cebu City")));
        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        assertEquals("Enter a valid Philippine mobile number (e.g. 09171234567).", exception.getReason());
    }

    @Test
    void profileUpdateRejectsPinsOutsideThePhilippines() {
        UserAccount current = new UserAccount("user-24", "uid-24", "Pin User", "pin@example.com",
                "CUSTOMER", true, null, null);
        when(users.findById("user-24")).thenReturn(Optional.of(current));
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> new AuthService(users, "").updateProfile(
                        new FirebasePrincipal("uid-24", current.email(), current.fullName(), "user-24", current.role(), null, null),
                        new ProfileUpdateRequest("Pin User", null, "Cebu City", 51.5, -0.12)));
        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        assertEquals("Choose a pin inside the Philippines (latitude 4.5 to 21.5, longitude 116 to 127).",
                exception.getReason());
    }

    @Test
    void profileResponseIncludesSavedPin() {
        UserAccount account = new UserAccount("user-25", "uid-25", "Pin User", "pin@example.com",
                "CUSTOMER", true, null, null, "09171234567", "Cebu City", 10.3157, 123.8854, null, null);
        when(users.findById("user-25")).thenReturn(Optional.of(account));
        ProfileResponse response = new AuthService(users, "").getProfile(
                new FirebasePrincipal("uid-25", account.email(), account.fullName(), "user-25", account.role(), null, null));
        assertEquals(10.3157, response.latitude());
        assertEquals(123.8854, response.longitude());
    }

    @Test
    void profilePhotoMustLiveUnderTheUsersOwnStoragePath() {
        UserAccount current = new UserAccount("user-27", "uid-27", "Photo User", "photo@example.com",
                "CUSTOMER", true, null, null);
        when(users.findById("user-27")).thenReturn(Optional.of(current));
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> new AuthService(users, "").updatePhoto(
                        new FirebasePrincipal("uid-27", current.email(), current.fullName(), "user-27", current.role(), null, null),
                        new ProfilePhotoRequest(
                                "https://firebasestorage.googleapis.com/v0/b/app.appspot.com/o/users%2Fother-uid%2Fprofile-photo?alt=media")));
        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        assertEquals("Upload the photo to your own account before saving it.", exception.getReason());
    }

    @Test
    void profilePhotoStoresTheUsersOwnDownloadUrl() {
        String url = "https://firebasestorage.googleapis.com/v0/b/app.appspot.com/o/users%2Fuid-28%2Fprofile-photo?alt=media&token=t";
        UserAccount current = new UserAccount("user-28", "uid-28", "Photo User", "photo@example.com",
                "CUSTOMER", true, null, null);
        UserAccount updated = new UserAccount("user-28", "uid-28", "Photo User", "photo@example.com",
                "CUSTOMER", true, null, null, null, null, null, null, null, null, url);
        when(users.findById("user-28")).thenReturn(Optional.of(current));
        when(users.updateProfilePhoto("user-28", url)).thenReturn(updated);
        ProfileResponse response = new AuthService(users, "").updatePhoto(
                new FirebasePrincipal("uid-28", current.email(), current.fullName(), "user-28", current.role(), null, null),
                new ProfilePhotoRequest(url));
        assertEquals(url, response.photoUrl());
    }

    @Test
    void removingTheProfilePhotoClearsTheStoredUrl() {
        UserAccount current = new UserAccount("user-29", "uid-29", "Photo User", "photo@example.com",
                "CUSTOMER", true, null, null);
        UserAccount cleared = new UserAccount("user-29", "uid-29", "Photo User", "photo@example.com",
                "CUSTOMER", true, null, null);
        when(users.findById("user-29")).thenReturn(Optional.of(current));
        when(users.updateProfilePhoto("user-29", null)).thenReturn(cleared);
        ProfileResponse response = new AuthService(users, "").removePhoto(
                new FirebasePrincipal("uid-29", current.email(), current.fullName(), "user-29", current.role(), null, null));
        assertEquals(null, response.photoUrl());
        verify(users).updateProfilePhoto("user-29", null);
    }

    @Test
    void sessionResponseCarriesSavedPinForDirections() {
        FirebaseIdentity identity = new FirebaseIdentity("customer-uid", "customer@example.com", "Customer");
        UserAccount customer = new UserAccount("user-26", "customer-uid", "Customer", identity.email(),
                "CUSTOMER", true, null, null, "09171234567", "Cebu City", 10.3157, 123.8854, null, null);
        when(users.findByFirebaseUid(identity.uid())).thenReturn(Optional.of(customer));
        AuthSessionResponse response = new AuthService(users, "").createOrLoadSession(identity);
        assertEquals(10.3157, response.latitude());
        assertEquals(123.8854, response.longitude());
    }

    private static UserAccount account(String uid, String email, String role, String shopId) {
        return new UserAccount("user-9", uid, "Account", email, role, true, shopId, null);
    }
}
