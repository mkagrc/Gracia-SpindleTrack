package com.spindletrack.common.repository;

import com.spindletrack.common.model.UserAccount;
import com.spindletrack.common.util.FirestoreSupport;
import com.spindletrack.common.service.SessionAccountCache;
import com.spindletrack.security.FirebaseAdminTokenVerifier;
import com.spindletrack.owner.service.OwnerShopService;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Transaction;
import com.google.cloud.Timestamp;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Repository;
import org.springframework.web.server.ResponseStatusException;

@Repository
public class UserAccountRepository {
    private static final String USERS = "users";
    private static final String SHOPS = "shops";
    private static final String LOOKUPS = "userIdentityLookups";
    private static final String ADMIN_MARKER_COLLECTION = "systemMetadata";
    private static final String ADMIN_MARKER_ID = "platformAdmin";
    private final FirebaseAdminTokenVerifier firebase;
    private final SessionAccountCache sessionCache;

    public UserAccountRepository(FirebaseAdminTokenVerifier firebase) { this(firebase, new SessionAccountCache()); }

    @Autowired
    public UserAccountRepository(FirebaseAdminTokenVerifier firebase, SessionAccountCache sessionCache) {
        this.firebase = firebase;
        this.sessionCache = sessionCache;
    }

    public Optional<UserAccount> findByFirebaseUid(String uid) {
        if (uid == null || uid.isBlank()) return Optional.empty();
        Optional<UserAccount> cached = sessionCache.get(uid);
        if (cached != null) return cached;
        Optional<UserAccount> loaded = findByLookup("uid", uid);
        sessionCache.put(uid, loaded);
        return loaded;
    }
    public Optional<UserAccount> findByEmail(String email) { return findByLookup("email", normalizeEmail(email)); }
    public Optional<UserAccount> findById(String userId) {
        if (userId == null || userId.isBlank()) return Optional.empty();
        Firestore db = firebase.firestore();
        DocumentSnapshot user = FirestoreSupport.await(db.collection(USERS).document(userId).get());
        return user.exists() ? Optional.of(mapAccount(db, user)) : Optional.empty();
    }

    public UserAccount updateProfile(String userId, String fullName, String mobileNumber, String address,
            Double latitude, Double longitude) {
        Firestore db = firebase.firestore();
        DocumentReference user = db.collection(USERS).document(userId);
        Map<String, Object> update = new HashMap<>();
        update.put("displayName", fullName.trim());
        update.put("mobileNumber", blankToNull(mobileNumber));
        update.put("address", blankToNull(address));
        update.put("latitude", latitude);
        update.put("longitude", longitude);
        update.put("updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
        FirestoreSupport.await(user.update(update));
        UserAccount refreshed = findById(userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in before continuing."));
        sessionCache.invalidate(refreshed.firebaseUid());
        return refreshed;
    }

    public UserAccount updateProfilePhoto(String userId, String photoUrl) {
        Firestore db = firebase.firestore();
        DocumentReference user = db.collection(USERS).document(userId);
        Map<String, Object> update = new HashMap<>();
        update.put("photoUrl", blankToNull(photoUrl));
        update.put("updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
        FirestoreSupport.await(user.update(update));
        UserAccount refreshed = findById(userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in before continuing."));
        sessionCache.invalidate(refreshed.firebaseUid());
        return refreshed;
    }

    public Optional<UserAccount> findVerifiedCustomerByEmail(String email) {
        String normalized = normalizeEmail(email);
        if (normalized.isBlank()) return Optional.empty();
        UserAccount account = findByEmail(normalized).orElse(null);
        if (account == null || !account.active() || !"CUSTOMER".equals(account.role())) return Optional.empty();
        DocumentSnapshot user = FirestoreSupport.await(firebase.firestore().collection(USERS).document(account.id()).get());
        if (!user.exists() || !Boolean.TRUE.equals(user.getBoolean("emailVerified"))
                || !normalized.equals(user.getString("normalizedEmail"))) return Optional.empty();
        return Optional.of(account);
    }

    public Optional<String> findShopName(String shopId) {
        if (shopId == null) return Optional.empty();
        DocumentSnapshot shop = FirestoreSupport.await(firebase.firestore().collection(SHOPS).document(shopId).get());
        return shop.exists() ? Optional.ofNullable(shop.getString("name")) : Optional.empty();
    }

    public Optional<String> findShopImageUrl(String shopId) {
        if (shopId == null) return Optional.empty();
        DocumentSnapshot shop = FirestoreSupport.await(firebase.firestore().collection(SHOPS).document(shopId).get());
        return shop.exists() ? Optional.ofNullable(OwnerShopService.profileImageUrl(shop)) : Optional.empty();
    }

    public void insertFirebaseUser(String uid, String displayName, String email, String role) {
        Firestore db = firebase.firestore();
        String normalized = normalizeEmail(email);
        FirestoreSupport.transact(db, tx -> {
            DocumentReference uidLookup = lookup("uid", uid);
            DocumentReference emailLookup = lookup("email", normalized);
            DocumentSnapshot uidExisting = FirestoreSupport.await(tx.get(uidLookup));
            DocumentSnapshot emailExisting = FirestoreSupport.await(tx.get(emailLookup));
            DocumentReference adminMarker = db.collection(ADMIN_MARKER_COLLECTION).document(ADMIN_MARKER_ID);
            DocumentSnapshot adminSnapshot = "PLATFORM_ADMIN".equals(role) ? FirestoreSupport.await(tx.get(adminMarker)) : null;
            boolean uidTaken = pointerTargetsExistingUser(db, tx, uidExisting);
            boolean emailTaken = pointerTargetsExistingUser(db, tx, emailExisting);
            if (uidTaken || emailTaken) throw new ResponseStatusException(HttpStatus.CONFLICT, "Please use another account.");
            if (adminSnapshot != null && adminSnapshot.exists()) throw new ResponseStatusException(HttpStatus.CONFLICT, "A platform administrator is already configured.");
            if (uidExisting.exists()) tx.delete(uidLookup);
            if (emailExisting.exists()) tx.delete(emailLookup);
            DocumentReference user = db.collection(USERS).document();
            Map<String, Object> data = new HashMap<>();
            data.put("firebaseUid", uid);
            data.put("email", email == null ? "" : email.trim());
            data.put("normalizedEmail", normalized);
            data.put("displayName", displayName);
            data.put("role", role);
            data.put("emailVerified", true);
            data.put("active", true);
            data.put("shopId", null);
            data.put("createdAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            data.put("lastLoginAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            data.put("updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            tx.create(user, data);
            tx.create(uidLookup, Map.of("userId", user.getId()));
            tx.create(emailLookup, Map.of("userId", user.getId()));
            if (adminSnapshot != null) tx.create(adminMarker, Map.of("userId", user.getId()));
            return null;
        });
        sessionCache.invalidate(uid);
    }

    public void bindAndPromotePlatformAdmin(String userId, String uid, String displayName, String email) {
        Firestore db = firebase.firestore();
        FirestoreSupport.transact(db, tx -> {
            DocumentReference user = db.collection(USERS).document(userId);
            DocumentSnapshot current = FirestoreSupport.await(tx.get(user));
            DocumentReference adminMarker = db.collection(ADMIN_MARKER_COLLECTION).document(ADMIN_MARKER_ID);
            DocumentSnapshot admin = FirestoreSupport.await(tx.get(adminMarker));
            String normalized = normalizeEmail(email);
            DocumentReference uidLookup = lookup("uid", uid);
            DocumentReference emailLookup = lookup("email", normalized);
            DocumentSnapshot uidExisting = FirestoreSupport.await(tx.get(uidLookup));
            DocumentSnapshot emailExisting = FirestoreSupport.await(tx.get(emailLookup));
            if (!current.exists()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Please use another account.");
            assertAdminSlotAvailable(admin, userId);
            boolean uidTaken = pointerBlockedByAnotherUser(db, tx, uidExisting, userId);
            boolean emailTaken = pointerBlockedByAnotherUser(db, tx, emailExisting, userId);
            if (uidTaken || emailTaken) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Please use another account.");
            }
            if (uidExisting.exists() && !userId.equals(uidExisting.getString("userId"))) tx.delete(uidLookup);
            if (emailExisting.exists() && !userId.equals(emailExisting.getString("userId"))) tx.delete(emailLookup);
            Map<String, Object> update = identityUpdate(uid, displayName, email);
            update.put("role", "PLATFORM_ADMIN");
            update.put("shopId", com.google.cloud.firestore.FieldValue.delete());
            update.put("updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            tx.update(user, update);
            tx.set(uidLookup, Map.of("userId", userId));
            tx.set(emailLookup, Map.of("userId", userId));
            if (!admin.exists()) tx.create(adminMarker, Map.of("userId", userId));
            return null;
        });
        sessionCache.invalidate(uid);
    }

    public void updateIdentity(String userId, String uid, String displayName, String email) {
        Firestore db = firebase.firestore();
        FirestoreSupport.transact(db, tx -> {
            DocumentReference user = db.collection(USERS).document(userId);
            DocumentSnapshot current = FirestoreSupport.await(tx.get(user));
            if (!current.exists()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in before continuing.");
            String normalized = normalizeEmail(email);
            String priorEmail = normalizeEmail(firstNonBlank(current.getString("normalizedEmail"), current.getString("email")));
            DocumentReference emailLookup = lookup("email", normalized);
            DocumentReference uidLookup = lookup("uid", uid);
            DocumentSnapshot emailExisting = FirestoreSupport.await(tx.get(emailLookup));
            DocumentSnapshot uidExisting = FirestoreSupport.await(tx.get(uidLookup));
            boolean emailTaken = pointerBlockedByAnotherUser(db, tx, emailExisting, userId);
            boolean uidTaken = pointerBlockedByAnotherUser(db, tx, uidExisting, userId);
            if (emailTaken || uidTaken) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Please use another account.");
            }
            if (emailExisting.exists() && !userId.equals(emailExisting.getString("userId"))) tx.delete(emailLookup);
            if (uidExisting.exists() && !userId.equals(uidExisting.getString("userId"))) tx.delete(uidLookup);
            if (!priorEmail.isBlank() && !priorEmail.equals(normalized)) tx.delete(lookup("email", priorEmail));
            tx.set(emailLookup, Map.of("userId", userId));
            tx.set(uidLookup, Map.of("userId", userId));
            Map<String, Object> update = identityUpdate(uid, displayName, email);
            update.put("updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            tx.update(user, update);
            return null;
        });
        sessionCache.invalidate(uid);
    }

    public void promotePlatformAdmin(String userId) {
        Firestore db = firebase.firestore();
        DocumentReference user = db.collection(USERS).document(userId);
        DocumentReference adminMarker = db.collection(ADMIN_MARKER_COLLECTION).document(ADMIN_MARKER_ID);
        String uid = FirestoreSupport.transact(db, tx -> {
            DocumentSnapshot snapshot = FirestoreSupport.await(tx.get(user));
            DocumentSnapshot admin = FirestoreSupport.await(tx.get(adminMarker));
            if (!snapshot.exists()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in before continuing.");
            assertAdminSlotAvailable(admin, userId);
            tx.update(user, Map.of("role", "PLATFORM_ADMIN", "shopId", com.google.cloud.firestore.FieldValue.delete(), "updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp()));
            if (!admin.exists()) tx.create(adminMarker, Map.of("userId", userId));
            return snapshot.getString("firebaseUid");
        });
        sessionCache.invalidate(uid);
    }

    public void demotePlatformAdmin(String userId) {
        Firestore db = firebase.firestore();
        DocumentReference user = db.collection(USERS).document(userId);
        DocumentReference adminMarker = db.collection(ADMIN_MARKER_COLLECTION).document(ADMIN_MARKER_ID);
        String uid = FirestoreSupport.transact(db, tx -> {
            DocumentSnapshot snapshot = FirestoreSupport.await(tx.get(user));
            DocumentSnapshot admin = FirestoreSupport.await(tx.get(adminMarker));
            if (!snapshot.exists()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in before continuing.");
            Map<String, Object> update = new HashMap<>();
            update.put("role", "CUSTOMER");
            update.put("shopId", null);
            update.put("updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            tx.update(user, update);
            if (admin.exists() && userId.equals(admin.getString("userId"))) tx.delete(adminMarker);
            return snapshot.getString("firebaseUid");
        });
        sessionCache.invalidate(uid);
    }

    /** Removes both identity pointers so the same email can sign up again after an account deletion. */
    public void deleteIdentityLookups(String uid, String email) {
        String normalized = normalizeEmail(email);
        com.google.cloud.firestore.WriteBatch batch = firebase.firestore().batch();
        if (uid != null && !uid.isBlank()) batch.delete(lookup("uid", uid));
        if (!normalized.isBlank()) batch.delete(lookup("email", normalized));
        FirestoreSupport.await(batch.commit());
        sessionCache.invalidate(uid);
    }

    public void setSessionClaims(String uid, String role, String shopId) { firebase.setSessionClaims(uid, role, shopId); }

    public void invalidateSession(String firebaseUid) { sessionCache.invalidate(firebaseUid); }

    private Optional<UserAccount> findByLookup(String kind, String value) {
        if (value == null || value.isBlank()) return Optional.empty();
        Firestore db = firebase.firestore();
        DocumentSnapshot pointer = FirestoreSupport.await(lookup(kind, value).get());
        if (!pointer.exists()) return Optional.empty();
        String userId = pointer.getString("userId");
        if (userId == null) return Optional.empty();
        DocumentSnapshot user = FirestoreSupport.await(db.collection(USERS).document(userId).get());
        return user.exists() ? Optional.of(mapAccount(db, user)) : Optional.empty();
    }

    private UserAccount mapAccount(Firestore db, DocumentSnapshot snapshot) {
        String shopId = snapshot.getString("shopId");
        String shopStatus = null;
        if (shopId != null) {
            DocumentSnapshot shop = FirestoreSupport.await(db.collection(SHOPS).document(shopId).get());
            if (shop.exists()) shopStatus = shop.getString("status");
        }
        Instant createdAt = null;
        Object createdValue = snapshot.get("createdAt");
        if (createdValue instanceof Timestamp timestamp) createdAt = timestamp.toDate().toInstant();
        return new UserAccount(snapshot.getId(), snapshot.getString("firebaseUid"),
                firstNonBlank(snapshot.getString("displayName"), snapshot.getString("fullName")),
                firstNonBlank(snapshot.getString("email"), snapshot.getString("normalizedEmail")),
                snapshot.getString("role"), Boolean.TRUE.equals(snapshot.getBoolean("active")), shopId, shopStatus,
                snapshot.getString("mobileNumber"), snapshot.getString("address"),
                snapshot.getDouble("latitude"), snapshot.getDouble("longitude"), createdAt,
                snapshot.getString("pendingShopId"), snapshot.getString("photoUrl"));
    }

    private DocumentReference lookup(String kind, String value) { return firebase.firestore().collection(LOOKUPS).document(hash(kind + ":" + value)); }
    private static Map<String, Object> identityUpdate(String uid, String displayName, String email) {
        Map<String, Object> update = new HashMap<>();
        update.put("firebaseUid", uid);
        update.put("displayName", displayName);
        update.put("email", email == null ? "" : email.trim());
        update.put("normalizedEmail", normalizeEmail(email));
        update.put("emailVerified", true);
        update.put("lastLoginAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
        return update;
    }
    private static void assertAdminSlotAvailable(DocumentSnapshot admin, String userId) {
        if (admin.exists() && !userId.equals(admin.getString("userId"))) throw new ResponseStatusException(HttpStatus.CONFLICT, "A platform administrator is already configured.");
    }
    private static boolean pointerBlockedByAnotherUser(Firestore db, Transaction tx, DocumentSnapshot pointer, String userId) {
        if (!pointer.exists() || userId.equals(pointer.getString("userId"))) return false;
        return pointerTargetsExistingUser(db, tx, pointer);
    }
    private static boolean pointerTargetsExistingUser(Firestore db, Transaction tx, DocumentSnapshot pointer) {
        if (!pointer.exists()) return false;
        String targetId = pointer.getString("userId");
        return targetId != null && !targetId.isBlank()
                && FirestoreSupport.await(tx.get(db.collection(USERS).document(targetId))).exists();
    }
    public static String normalizeEmail(String email) { return email == null ? "" : email.trim().toLowerCase(Locale.ROOT); }
    private static String firstNonBlank(String first, String fallback) { return first == null || first.isBlank() ? fallback : first; }
    private static String blankToNull(String value) { return value == null || value.isBlank() ? null : value.trim(); }
    private static String hash(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException exception) { throw new IllegalStateException("SHA-256 is unavailable.", exception); }
    }
}
