package com.spindletrack.common.service;

import com.spindletrack.common.model.UserAccount;
import com.spindletrack.common.dto.ProfileUpdateRequest;
import com.spindletrack.common.dto.ProfilePhotoRequest;
import com.spindletrack.common.dto.ProfileResponse;
import com.spindletrack.common.repository.UserAccountRepository;
import com.spindletrack.common.dto.AuthSessionResponse;
import com.spindletrack.common.util.PhilippineMobile;
import com.spindletrack.security.FirebaseIdentity;
import com.spindletrack.security.FirebasePrincipal;

import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {
    private final UserAccountRepository users;
    private final String adminEmail;

    public AuthService(UserAccountRepository users, @Value("${spindletrack.auth.admin-email:}") String adminEmail) {
        this.users = users;
        this.adminEmail = normalizeEmail(adminEmail);
    }

    public AuthSessionResponse createOrLoadSession(FirebaseIdentity identity) {
        if (identity == null || !identity.emailVerified()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Please verify your email before signing in.");
        }
        boolean isConfiguredAdmin = isAdminEmail(identity.email());
        UserAccount account = users.findByFirebaseUid(identity.uid()).orElse(null);

        if (account == null) {
            UserAccount emailMatch = users.findByEmail(identity.email()).orElse(null);
            if (emailMatch != null) {
                if (!isConfiguredAdmin || (emailMatch.firebaseUid() != null && !emailMatch.firebaseUid().equals(identity.uid()))) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Please use another account.");
                }
                if (!emailMatch.active()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account is inactive.");
                users.bindAndPromotePlatformAdmin(emailMatch.id(), identity.uid(), displayName(identity), identity.email());
                account = users.findByFirebaseUid(identity.uid()).orElseThrow();
            } else {
                // Step 5 TODO: staff accounts must only be created by a verified owner invitation; never accept a client role.
                String assignedRole = isConfiguredAdmin ? "PLATFORM_ADMIN" : "CUSTOMER";
                try {
                    users.insertFirebaseUser(identity.uid(), displayName(identity), identity.email(), assignedRole);
                } catch (ResponseStatusException conflict) {
                    // A concurrent sign-in for this UID may have committed while this transaction retried.
                    UserAccount concurrent = users.findByFirebaseUid(identity.uid()).orElse(null);
                    if (concurrent == null) throw conflict;
                }
                account = users.findByFirebaseUid(identity.uid()).orElseThrow();
            }
        } else {
            if (!account.active()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account is inactive.");
            if (isConfiguredAdmin) {
                users.promotePlatformAdmin(account.id());
            } else if (!isConfiguredAdmin && "PLATFORM_ADMIN".equals(account.role())) {
                users.demotePlatformAdmin(account.id());
            }
            users.updateIdentity(account.id(), identity.uid(), displayName(identity), identity.email());
            account = users.findByFirebaseUid(identity.uid()).orElseThrow();
        }

        AuthSessionResponse.ShopInfo shop = null;
        if (account.shopId() != null && ("OWNER".equals(account.role()) || "STAFF".equals(account.role()))) {
            shop = new AuthSessionResponse.ShopInfo(account.shopId(), users.findShopName(account.shopId()).orElse(""),
                    account.shopStatus(), users.findShopImageUrl(account.shopId()).orElse(null));
        }
        // RTDB rules trust only claims minted here after resolving the authoritative Firestore account.
        users.setSessionClaims(identity.uid(), account.role(), account.shopId());
        return new AuthSessionResponse(account.id(), account.fullName(), account.email(), account.role(),
                account.shopId(), account.shopStatus(), shop, account.pendingShopId(),
                account.latitude(), account.longitude(), account.photoUrl());
    }

    public ProfileResponse getProfile(FirebasePrincipal principal) {
        UserAccount account = currentAccount(principal);
        return toProfile(account);
    }

    public ProfileResponse updateProfile(FirebasePrincipal principal, ProfileUpdateRequest request) {
        UserAccount current = currentAccount(principal);
        String mobileNumber = normalizeMobile(request.mobileNumber());
        verifyLocation(request.latitude(), request.longitude());
        UserAccount updated = users.updateProfile(current.id(), request.fullName(), mobileNumber,
                request.address(), request.latitude(), request.longitude());
        return toProfile(updated);
    }

    private static String normalizeMobile(String value) {
        if (value == null || value.isBlank()) return null;
        return PhilippineMobile.normalize(value).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "Enter a valid Philippine mobile number (e.g. 09171234567)."));
    }

    private static void verifyLocation(Double latitude, Double longitude) {
        if ((latitude == null) != (longitude == null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Latitude and longitude must both be provided or both omitted.");
        }
        if (latitude == null) return;
        if (latitude >= 4.5 && latitude <= 21.5 && longitude >= 116.0 && longitude <= 127.0) return;
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Choose a pin inside the Philippines (latitude 4.5 to 21.5, longitude 116 to 127).");
    }

    public ProfileResponse updatePhoto(FirebasePrincipal principal, ProfilePhotoRequest request) {
        UserAccount current = currentAccount(principal);
        String photoUrl = request.photoUrl() == null ? "" : request.photoUrl().trim();
        requireOwnPhotoUrl(principal.uid(), photoUrl);
        return toProfile(users.updateProfilePhoto(current.id(), photoUrl));
    }

    public ProfileResponse removePhoto(FirebasePrincipal principal) {
        UserAccount current = currentAccount(principal);
        return toProfile(users.updateProfilePhoto(current.id(), null));
    }

    /** Only files stored under the caller's own users/{uid}/ prefix may be attached. */
    private static void requireOwnPhotoUrl(String uid, String photoUrl) {
        if (uid == null || uid.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in before continuing.");
        }
        boolean ownPath = photoUrl.contains("users%2F" + uid + "%2F")
                || photoUrl.contains("users/" + uid + "/");
        if (!ownPath) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Upload the photo to your own account before saving it.");
        }
    }

    private UserAccount currentAccount(FirebasePrincipal principal) {
        if (principal == null || principal.userId() == null || principal.userId().isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in before continuing.");
        }
        UserAccount account = users.findById(principal.userId()).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in before continuing."));
        if (!account.active()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account is inactive.");
        return account;
    }

    private static ProfileResponse toProfile(UserAccount account) {
        return new ProfileResponse(account.fullName(), account.email(), account.mobileNumber(), account.address(),
                account.photoUrl(), account.latitude(), account.longitude(), account.createdAt(), account.role());
    }

    private boolean isAdminEmail(String email) { return !adminEmail.isBlank() && adminEmail.equals(normalizeEmail(email)); }

    private static String displayName(FirebaseIdentity identity) {
        String name = identity.displayName();
        if (name == null || name.isBlank()) name = identity.email().split("@", 2)[0];
        return name.length() <= 160 ? name : name.substring(0, 160);
    }

    private static String normalizeEmail(String value) { return value == null ? "" : value.trim().toLowerCase(Locale.ROOT); }
}
