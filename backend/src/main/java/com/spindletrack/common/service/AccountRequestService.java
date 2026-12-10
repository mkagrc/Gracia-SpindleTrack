package com.spindletrack.common.service;

import com.spindletrack.common.dto.AccountRequestCreateRequest;
import com.spindletrack.common.dto.AccountRequestView;
import com.spindletrack.common.dto.DeactivatedAccountView;
import com.spindletrack.common.model.UserAccount;
import com.spindletrack.common.repository.AccountRequestRepository;
import com.spindletrack.common.repository.AccountRequestRepository.AccountRequestRecord;
import com.spindletrack.common.repository.UserAccountRepository;
import com.spindletrack.security.FirebaseAdminTokenVerifier;
import com.spindletrack.security.FirebasePrincipal;

import java.util.ArrayList;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AccountRequestService {
    private final AccountRequestRepository requests;
    private final UserAccountRepository users;
    private final FirebaseAdminTokenVerifier firebase;
    private final SessionAccountCache sessionCache;
    private final FirebaseStorageCleanup storage;

    public AccountRequestService(AccountRequestRepository requests, UserAccountRepository users,
            FirebaseAdminTokenVerifier firebase, SessionAccountCache sessionCache, FirebaseStorageCleanup storage) {
        this.requests = requests;
        this.users = users;
        this.firebase = firebase;
        this.sessionCache = sessionCache;
        this.storage = storage;
    }

    public AccountRequestView submit(FirebasePrincipal principal, AccountRequestCreateRequest request) {
        requireAccount(principal);
        UserAccount account = users.findById(principal.userId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in before continuing."));
        return view(requests.submit(account, request.type(), request.reason()));
    }

    public AccountRequestView mine(FirebasePrincipal principal) {
        requireAccount(principal);
        return requests.find(principal.userId()).map(AccountRequestService::view).orElse(null);
    }

    public List<AccountRequestView> pending(FirebasePrincipal admin) {
        requireAdmin(admin);
        return requests.pending().stream().map(AccountRequestService::view).toList();
    }

    public List<DeactivatedAccountView> deactivated(FirebasePrincipal admin) {
        requireAdmin(admin);
        return requests.deactivated();
    }

    public AccountRequestView approve(String targetUserId, FirebasePrincipal admin) {
        requireAdmin(admin);
        AccountRequestRecord request = pendingRequest(targetUserId);
        if ("DEACTIVATE".equals(request.type())) {
            if (request.firebaseUid() != null) firebase.setUserDisabled(request.firebaseUid(), true);
            AccountRequestRecord decided = requests.decideDeactivation(targetUserId, admin.userId());
            sessionCache.invalidate(request.firebaseUid());
            return view(decided);
        }
        if (!"DELETE".equals(request.type())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown account request type.");
        }
        return view(deleteAccount(targetUserId, admin, request));
    }

    public AccountRequestView reject(String targetUserId, FirebasePrincipal admin, String reason) {
        requireAdmin(admin);
        String decisionReason = reason == null || reason.isBlank() ? null : reason.trim();
        return view(requests.decideReject(targetUserId, admin.userId(), decisionReason));
    }

    public void reactivate(String targetUserId, FirebasePrincipal admin) {
        requireAdmin(admin);
        UserAccount account = users.findById(targetUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "The account no longer exists."));
        if (account.active()) throw new ResponseStatusException(HttpStatus.CONFLICT, "This account is already active.");
        if (account.firebaseUid() != null && !account.firebaseUid().isBlank()) {
            firebase.setUserDisabled(account.firebaseUid(), false);
        }
        requests.reactivate(targetUserId, admin.userId());
        sessionCache.invalidate(account.firebaseUid());
    }

    private AccountRequestRecord deleteAccount(String targetUserId, FirebasePrincipal admin, AccountRequestRecord request) {
        String uid = request.firebaseUid();
        if (uid != null && uid.equals(admin.uid()) || targetUserId.equals(admin.userId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You cannot delete your own account.");
        }
        UserAccount account = users.findById(targetUserId).orElse(null);
        if (account != null) {
            if ("PLATFORM_ADMIN".equals(account.role()) && requests.isLastActiveAdmin(account.role())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "The last platform administrator cannot be deleted. Promote another administrator first.");
            }
            if (requests.ownerHasActiveShop(account)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "This owner still has an active shop. Deactivate the shop before deleting the account.");
            }
        }
        List<String> warnings = new ArrayList<>();
        try {
            if (account != null && "STAFF".equals(account.role())) {
                String staffUid = requests.releaseStaff(targetUserId);
                if (staffUid != null) firebase.setSessionClaims(staffUid, "CUSTOMER", null);
            }
            requests.anonymizeOrders(targetUserId);
            if (uid != null && !uid.isBlank()) firebase.deleteAuthUser(uid);
            users.deleteIdentityLookups(uid, request.email());
            requests.purgeAccountRecords(targetUserId, uid, UserAccountRepository.normalizeEmail(request.email()));
            try {
                firebase.deletePresenceNodes(uid);
            } catch (RuntimeException exception) {
                warnings.add("presence node");
            }
            try {
                storage.deleteProfilePhoto(uid);
            } catch (RuntimeException exception) {
                warnings.add("profile picture");
            }
            sessionCache.invalidate(uid);
            String warning = warnings.isEmpty() ? null
                    : "Skipped cleanup for: " + String.join(", ", warnings) + ".";
            return requests.markDeletionComplete(targetUserId, admin.userId(), warning);
        } catch (ResponseStatusException status) {
            throw status;
        } catch (RuntimeException failure) {
            String message = "Account deletion stopped at a failed step. Completed steps are safe to repeat; fix the problem and retry.";
            requests.recordFailure(targetUserId, message);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, message);
        }
    }

    private AccountRequestRecord pendingRequest(String targetUserId) {
        AccountRequestRecord request = requests.find(targetUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account request was not found."));
        if (!"PENDING".equals(request.status())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This account request has already been decided.");
        }
        return request;
    }

    private static AccountRequestView view(AccountRequestRecord record) {
        return new AccountRequestView(record.userId(), record.type(), record.status(), record.reason(),
                record.decisionReason(), record.fullName(), record.email(), record.role(),
                record.createdAt(), record.decidedAt(), record.lastError());
    }

    private static void requireAccount(FirebasePrincipal principal) {
        if (principal == null || principal.userId() == null || principal.userId().isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in before continuing.");
        }
    }

    private static void requireAdmin(FirebasePrincipal admin) {
        if (admin == null || !"PLATFORM_ADMIN".equals(admin.role())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Platform administrator access is required.");
        }
    }
}
