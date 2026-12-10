package com.spindletrack.common.repository;

import com.spindletrack.common.dto.DeactivatedAccountView;
import com.spindletrack.common.model.UserAccount;
import com.spindletrack.common.util.FirestoreSupport;
import com.spindletrack.security.FirebaseAdminTokenVerifier;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.FieldValue;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import com.google.cloud.firestore.QuerySnapshot;
import com.google.cloud.firestore.WriteBatch;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Repository;
import org.springframework.web.server.ResponseStatusException;

@Repository
public class AccountRequestRepository {
    private static final String REQUESTS = "accountRequests";
    private static final String USERS = "users";
    private static final String SHOPS = "shops";
    private static final String ORDERS = "orders";
    private static final String NOTIFICATIONS = "notifications";
    private static final String INVITATIONS = "staffInvitations";
    private static final String AUDIT = "accountAudit";
    private static final String ADMIN_MARKERS = "systemMetadata";
    private static final String ADMIN_MARKER_ID = "platformAdmin";
    private static final int BATCH_LIMIT = 400;
    private final FirebaseAdminTokenVerifier firebase;

    public AccountRequestRepository(FirebaseAdminTokenVerifier firebase) {
        this.firebase = firebase;
    }

    public record AccountRequestRecord(
            String userId,
            String type,
            String status,
            String reason,
            String decisionReason,
            String fullName,
            String email,
            String role,
            String firebaseUid,
            LocalDateTime createdAt,
            LocalDateTime decidedAt,
            String lastError) {}

    public Optional<AccountRequestRecord> find(String userId) {
        if (userId == null || userId.isBlank()) return Optional.empty();
        DocumentSnapshot snapshot = FirestoreSupport.await(
                firebase.firestore().collection(REQUESTS).document(userId).get());
        return snapshot.exists() ? Optional.of(map(snapshot)) : Optional.empty();
    }

    /** One open request per user: the request document is keyed by the user id. */
    public AccountRequestRecord submit(UserAccount account, String type, String reason) {
        Firestore db = firebase.firestore();
        return FirestoreSupport.transact(db, tx -> {
            DocumentReference request = db.collection(REQUESTS).document(account.id());
            DocumentSnapshot existing = FirestoreSupport.await(tx.get(request));
            if (existing.exists() && "PENDING".equals(existing.getString("status"))) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "You already have a pending account request. Wait for the platform administrator to decide it.");
            }
            Map<String, Object> data = new HashMap<>();
            data.put("userId", account.id());
            data.put("firebaseUid", account.firebaseUid());
            data.put("fullName", account.fullName());
            data.put("email", account.email());
            data.put("role", account.role());
            data.put("type", type);
            data.put("status", "PENDING");
            data.put("reason", blankToNull(reason));
            data.put("decisionReason", null);
            data.put("createdAt", FieldValue.serverTimestamp());
            data.put("updatedAt", FieldValue.serverTimestamp());
            data.put("decidedBy", null);
            data.put("decidedAt", null);
            data.put("lastError", null);
            tx.set(request, data);
            return new AccountRequestRecord(account.id(), type, "PENDING", blankToNull(reason), null,
                    account.fullName(), account.email(), account.role(), account.firebaseUid(),
                    null, null, null);
        });
    }

    public AccountRequestRecord decideDeactivation(String userId, String adminUserId) {
        Firestore db = firebase.firestore();
        return FirestoreSupport.transact(db, tx -> {
            DocumentReference request = db.collection(REQUESTS).document(userId);
            DocumentReference user = db.collection(USERS).document(userId);
            DocumentSnapshot requestSnapshot = FirestoreSupport.await(tx.get(request));
            DocumentSnapshot userSnapshot = FirestoreSupport.await(tx.get(user));
            AccountRequestRecord record = requirePending(requestSnapshot);
            if (!userSnapshot.exists()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "The account no longer exists.");
            tx.update(user, Map.of("active", false, "status", "DEACTIVATED",
                    "updatedAt", FieldValue.serverTimestamp()));
            tx.update(request, decidedFields("APPROVED", adminUserId, null));
            tx.create(db.collection(AUDIT).document(), audit("ACCOUNT_DEACTIVATED", record, adminUserId, null));
            return record;
        });
    }

    public AccountRequestRecord decideReject(String userId, String adminUserId, String decisionReason) {
        Firestore db = firebase.firestore();
        return FirestoreSupport.transact(db, tx -> {
            DocumentReference request = db.collection(REQUESTS).document(userId);
            DocumentSnapshot requestSnapshot = FirestoreSupport.await(tx.get(request));
            AccountRequestRecord record = requirePending(requestSnapshot);
            Map<String, Object> update = decidedFields("REJECTED", adminUserId, decisionReason);
            tx.update(request, update);
            tx.create(db.collection(AUDIT).document(),
                    audit("ACCOUNT_REQUEST_REJECTED", record, adminUserId, decisionReason));
            return record;
        });
    }

    public boolean isLastActiveAdmin(String role) {
        if (!"PLATFORM_ADMIN".equals(role)) return false;
        QuerySnapshot admins = FirestoreSupport.await(firebase.firestore().collection(USERS)
                .whereEqualTo("role", "PLATFORM_ADMIN").get());
        long active = admins.getDocuments().stream()
                .filter(doc -> Boolean.TRUE.equals(doc.getBoolean("active"))).count();
        return active <= 1;
    }

    public boolean ownerHasActiveShop(UserAccount account) {
        if (!"OWNER".equals(account.role()) || account.shopId() == null || account.shopId().isBlank()) return false;
        DocumentSnapshot shop = FirestoreSupport.await(
                firebase.firestore().collection(SHOPS).document(account.shopId()).get());
        return shop.exists() && "ACTIVE".equals(shop.getString("status"));
    }

    /** Removes a staff account from its shop before the account itself is deleted. */
    public String releaseStaff(String userId) {
        Firestore db = firebase.firestore();
        return FirestoreSupport.transact(db, tx -> {
            DocumentReference user = db.collection(USERS).document(userId);
            DocumentSnapshot snapshot = FirestoreSupport.await(tx.get(user));
            if (!snapshot.exists()) return null;
            if ("STAFF".equals(snapshot.getString("role"))) {
                tx.update(user, Map.of("role", "CUSTOMER",
                        "shopId", FieldValue.delete(),
                        "updatedAt", FieldValue.serverTimestamp()));
            }
            return snapshot.getString("firebaseUid");
        });
    }

    public int anonymizeOrders(String userId) {
        Firestore db = firebase.firestore();
        QuerySnapshot rows = FirestoreSupport.await(db.collection(ORDERS)
                .whereEqualTo("customerUserId", userId).get());
        List<DocumentReference> references = rows.getDocuments().stream()
                .map(QueryDocumentSnapshot::getReference).toList();
        for (int start = 0; start < references.size(); start += BATCH_LIMIT) {
            WriteBatch batch = db.batch();
            for (DocumentReference reference : references.subList(start, Math.min(references.size(), start + BATCH_LIMIT))) {
                batch.update(reference, Map.of(
                        "customerUserId", FieldValue.delete(),
                        "customerName", "Deleted user",
                        "updatedAt", FieldValue.serverTimestamp()));
            }
            FirestoreSupport.await(batch.commit());
        }
        return references.size();
    }

    /** Deletes the account document, notifications, invitations, and the admin marker if it pointed here. */
    public void purgeAccountRecords(String userId, String firebaseUid, String normalizedEmail) {
        Firestore db = firebase.firestore();
        List<DocumentReference> doomed = new ArrayList<>();
        if (firebaseUid != null && !firebaseUid.isBlank()) {
            QuerySnapshot notifications = FirestoreSupport.await(db.collection(NOTIFICATIONS)
                    .whereEqualTo("firebaseUid", firebaseUid).get());
            notifications.getDocuments().forEach(doc -> doomed.add(doc.getReference()));
        }
        if (normalizedEmail != null && !normalizedEmail.isBlank()) {
            QuerySnapshot invitations = FirestoreSupport.await(db.collection(INVITATIONS)
                    .whereEqualTo("normalizedEmail", normalizedEmail).get());
            invitations.getDocuments().forEach(doc -> doomed.add(doc.getReference()));
        }
        DocumentReference marker = db.collection(ADMIN_MARKERS).document(ADMIN_MARKER_ID);
        DocumentSnapshot markerSnapshot = FirestoreSupport.await(marker.get());
        doomed.add(db.collection(USERS).document(userId));
        if (markerSnapshot.exists() && userId.equals(markerSnapshot.getString("userId"))) doomed.add(marker);
        for (int start = 0; start < doomed.size(); start += BATCH_LIMIT) {
            WriteBatch batch = db.batch();
            doomed.subList(start, Math.min(doomed.size(), start + BATCH_LIMIT)).forEach(batch::delete);
            FirestoreSupport.await(batch.commit());
        }
    }

    public AccountRequestRecord markDeletionComplete(String userId, String adminUserId, String cleanupWarning) {
        Firestore db = firebase.firestore();
        return FirestoreSupport.transact(db, tx -> {
            DocumentReference request = db.collection(REQUESTS).document(userId);
            DocumentReference marker = db.collection(ADMIN_MARKERS).document(ADMIN_MARKER_ID);
            DocumentSnapshot requestSnapshot = FirestoreSupport.await(tx.get(request));
            DocumentSnapshot markerSnapshot = FirestoreSupport.await(tx.get(marker));
            AccountRequestRecord record = requirePending(requestSnapshot);
            Map<String, Object> update = decidedFields("APPROVED", adminUserId, null);
            update.put("lastError", blankToNull(cleanupWarning));
            tx.update(request, update);
            tx.create(db.collection(AUDIT).document(),
                    audit("ACCOUNT_DELETED", record, adminUserId, cleanupWarning));
            if (markerSnapshot.exists() && userId.equals(markerSnapshot.getString("userId"))) tx.delete(marker);
            return record;
        });
    }

    public void recordFailure(String userId, String message) {
        try {
            FirestoreSupport.await(firebase.firestore().collection(REQUESTS).document(userId)
                    .update("lastError", message, "lastAttemptAt", FieldValue.serverTimestamp()));
        } catch (RuntimeException ignored) {
            // The original step failure is more useful than the bookkeeping failure.
        }
    }

    public List<AccountRequestRecord> pending() {
        QuerySnapshot rows = FirestoreSupport.await(firebase.firestore().collection(REQUESTS)
                .whereEqualTo("status", "PENDING").get());
        return rows.getDocuments().stream().map(this::map)
                .sorted(Comparator.comparing(AccountRequestRecord::createdAt,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    public List<DeactivatedAccountView> deactivated() {
        QuerySnapshot rows = FirestoreSupport.await(firebase.firestore().collection(USERS)
                .whereEqualTo("status", "DEACTIVATED").get());
        return rows.getDocuments().stream().map(doc -> new DeactivatedAccountView(
                doc.getId(), firstNonBlank(doc.getString("displayName"), doc.getString("fullName")),
                doc.getString("email"), doc.getString("role"),
                FirestoreSupport.dateTime(doc.get("updatedAt"))))
                .sorted(Comparator.comparing(DeactivatedAccountView::fullName,
                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList();
    }

    public void reactivate(String userId, String adminUserId) {
        Firestore db = firebase.firestore();
        FirestoreSupport.transact(db, tx -> {
            DocumentReference user = db.collection(USERS).document(userId);
            DocumentSnapshot snapshot = FirestoreSupport.await(tx.get(user));
            if (!snapshot.exists()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "The account no longer exists.");
            if (Boolean.TRUE.equals(snapshot.getBoolean("active"))) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "This account is already active.");
            }
            tx.update(user, Map.of("active", true, "status", "ACTIVE",
                    "updatedAt", FieldValue.serverTimestamp()));
            Map<String, Object> audit = new HashMap<>();
            audit.put("action", "ACCOUNT_REACTIVATED");
            audit.put("targetUserId", userId);
            audit.put("targetEmail", snapshot.getString("email"));
            audit.put("actedBy", adminUserId);
            audit.put("actedAt", FieldValue.serverTimestamp());
            tx.create(db.collection(AUDIT).document(), audit);
            return null;
        });
    }

    private AccountRequestRecord requirePending(DocumentSnapshot snapshot) {
        if (!snapshot.exists()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Account request was not found.");
        if (!"PENDING".equals(snapshot.getString("status"))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This account request has already been decided.");
        }
        return map(snapshot);
    }

    private AccountRequestRecord map(DocumentSnapshot snapshot) {
        return new AccountRequestRecord(snapshot.getId(), snapshot.getString("type"), snapshot.getString("status"),
                snapshot.getString("reason"), snapshot.getString("decisionReason"),
                snapshot.getString("fullName"), snapshot.getString("email"), snapshot.getString("role"),
                snapshot.getString("firebaseUid"),
                FirestoreSupport.dateTime(snapshot.get("createdAt")),
                FirestoreSupport.dateTime(snapshot.get("decidedAt")),
                snapshot.getString("lastError"));
    }

    private static Map<String, Object> decidedFields(String status, String adminUserId, String decisionReason) {
        Map<String, Object> update = new HashMap<>();
        update.put("status", status);
        update.put("decidedBy", adminUserId);
        update.put("decidedAt", FieldValue.serverTimestamp());
        update.put("updatedAt", FieldValue.serverTimestamp());
        update.put("decisionReason", blankToNull(decisionReason));
        return update;
    }

    private static Map<String, Object> audit(String action, AccountRequestRecord record, String adminUserId, String note) {
        Map<String, Object> audit = new HashMap<>();
        audit.put("action", action);
        audit.put("targetUserId", record.userId());
        audit.put("targetEmail", record.email());
        audit.put("requestType", record.type());
        audit.put("actedBy", adminUserId);
        audit.put("note", blankToNull(note));
        audit.put("actedAt", FieldValue.serverTimestamp());
        return audit;
    }

    private static String blankToNull(String value) { return value == null || value.isBlank() ? null : value.trim(); }
    private static String firstNonBlank(String first, String fallback) { return first == null || first.isBlank() ? fallback : first; }
}
