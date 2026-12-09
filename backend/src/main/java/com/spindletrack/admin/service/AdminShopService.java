package com.spindletrack.admin.service;

import com.spindletrack.owner.service.OwnerShopService;

import com.spindletrack.welcome.service.RegistrationNotificationService;
import com.spindletrack.welcome.service.ShopRegistrationService;

import com.spindletrack.security.FirebaseAdminTokenVerifier;

import com.spindletrack.common.util.ShopDocumentPolicy;
import com.spindletrack.common.repository.ShopDocumentRepository;
import com.spindletrack.common.dto.ShopHistoryEntry;
import com.spindletrack.common.util.FirestoreSupport;
import com.spindletrack.common.dto.ShopDocumentMetadata;
import com.spindletrack.common.service.ActiveServiceShopCache;
import com.spindletrack.common.service.SessionAccountCache;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Query;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AdminShopService {
    private static final int PAGE_SIZE = 20;
    private final FirebaseAdminTokenVerifier firebase;
    private final ShopDocumentRepository documents;
    private final ShopDocumentPolicy documentPolicy;
    private final RegistrationNotificationService notifications;
    private final SessionAccountCache sessionCache;
    private final ActiveServiceShopCache activeServiceShops;

    public AdminShopService(FirebaseAdminTokenVerifier firebase, ShopDocumentRepository documents,
            ShopDocumentPolicy documentPolicy, RegistrationNotificationService notifications) {
        this(firebase, documents, documentPolicy, notifications, new SessionAccountCache(), new ActiveServiceShopCache());
    }

    @Autowired
    public AdminShopService(FirebaseAdminTokenVerifier firebase, ShopDocumentRepository documents,
            ShopDocumentPolicy documentPolicy, RegistrationNotificationService notifications,
            SessionAccountCache sessionCache, ActiveServiceShopCache activeServiceShops) {
        this.firebase = firebase;
        this.documents = documents;
        this.documentPolicy = documentPolicy;
        this.notifications = notifications;
        this.sessionCache = sessionCache;
        this.activeServiceShops = activeServiceShops;
    }

    public record ShopListItem(String id, String name, String ownerName, String ownerEmail,
            java.time.LocalDateTime registrationDate, String status, int staffCount, int orderCount,
            String profileImageUrl) {}
    public record ShopStaff(String id, String name, String email, String status) {}
    public record ShopDetail(String id, String name, String address, String contactNumber,
            String status, String rejectionReason, java.time.LocalDateTime registrationDate,
            Owner owner, List<ShopStaff> staff, List<ShopDocumentMetadata> documents,
            int staffCount, int orderCount, String profileImageUrl,
            boolean possibleDuplicate, java.time.LocalDateTime termsAcceptedAt, String termsVersion) {}
    public record Owner(String id, String name, String email) {}
    public record PageResult(List<ShopListItem> content, int page, int size, long totalElements) {}

    public PageResult list(String status, String search, int page) {
        if (page < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page must be zero or greater.");
        String normalizedStatus = status == null || status.isBlank() ? null : status.trim().toUpperCase(Locale.ROOT);
        if (normalizedStatus != null && !List.of("PENDING", "CHANGES_REQUESTED", "ACTIVE", "REJECTED",
                "DEACTIVATED", "WITHDRAWN").contains(normalizedStatus)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown shop status filter.");
        }
        Firestore db = firebase.firestore();
        Query query = db.collection("shops");
        if (normalizedStatus != null) query = query.whereEqualTo("status", normalizedStatus);
        List<QueryDocumentSnapshot> shopDocs = FirestoreSupport.await(query.get()).getDocuments();
        List<QueryDocumentSnapshot> userDocs = FirestoreSupport.await(db.collection("users").get()).getDocuments();
        Map<String, List<QueryDocumentSnapshot>> usersByShop = userDocs.stream()
                .filter(doc -> doc.getString("shopId") != null)
                .collect(Collectors.groupingBy(doc -> doc.getString("shopId")));
        Map<String, QueryDocumentSnapshot> applicantsByShop = userDocs.stream()
                .filter(doc -> doc.getString("pendingShopId") != null)
                .collect(Collectors.toMap(doc -> doc.getString("pendingShopId"), doc -> doc, (a, b) -> a));
        String term = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        List<ShopListItem> filtered = new ArrayList<>();
        for (QueryDocumentSnapshot shop : shopDocs) {
            List<QueryDocumentSnapshot> attached = usersByShop.getOrDefault(shop.getId(), List.of());
            QueryDocumentSnapshot ownerDoc = attached.stream().filter(user -> "OWNER".equals(user.getString("role"))).findFirst().orElse(null);
            QueryDocumentSnapshot applicantDoc = applicantsByShop.get(shop.getId());
            QueryDocumentSnapshot primaryDoc = ownerDoc != null ? ownerDoc : applicantDoc;
            String ownerName = primaryDoc == null ? null : userName(primaryDoc);
            String ownerEmail = primaryDoc == null ? null : primaryDoc.getString("email");
            if (!term.isEmpty() && !contains(shop.getString("name"), term) && !contains(ownerName, term) && !contains(ownerEmail, term)) continue;
            int staffCount = (int) attached.stream().filter(user -> "STAFF".equals(user.getString("role"))).count();
            filtered.add(new ShopListItem(shop.getId(), shop.getString("name"), ownerName, ownerEmail,
                    FirestoreSupport.dateTime(shop.get("createdAt")), shop.getString("status"), staffCount, 0,
                    OwnerShopService.profileImageUrl(shop)));
        }
        filtered.sort(Comparator.comparingInt((ShopListItem item) -> List.of("PENDING", "CHANGES_REQUESTED")
                        .indexOf(item.status()) >= 0 ? List.of("PENDING", "CHANGES_REQUESTED").indexOf(item.status()) : 2)
                .thenComparing(ShopListItem::registrationDate, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(ShopListItem::id));
        long total = filtered.size();
        long start = (long) page * PAGE_SIZE;
        List<ShopListItem> content = start >= total ? List.of() : filtered.subList((int) start,
                (int) Math.min(total, start + PAGE_SIZE));
        Map<String, Integer> orderCounts = content.isEmpty() ? Map.of() : orderCounts(db);
        List<ShopListItem> counted = content.stream().map(item -> new ShopListItem(item.id(), item.name(),
                item.ownerName(), item.ownerEmail(), item.registrationDate(), item.status(), item.staffCount(),
                orderCounts.getOrDefault(item.id(), 0), item.profileImageUrl())).toList();
        return new PageResult(counted, page, PAGE_SIZE, total);
    }

    public ShopDetail detail(String id) {
        Firestore db = firebase.firestore();
        DocumentSnapshot shop = FirestoreSupport.await(db.collection("shops").document(id).get());
        if (!shop.exists()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Shop was not found.");
        List<QueryDocumentSnapshot> attached = FirestoreSupport.await(db.collection("users").whereEqualTo("shopId", id).get()).getDocuments();
        QueryDocumentSnapshot ownerDoc = attached.stream().filter(user -> "OWNER".equals(user.getString("role"))).findFirst().orElse(null);
        if (ownerDoc == null) {
            ownerDoc = FirestoreSupport.await(db.collection("users").whereEqualTo("pendingShopId", id).get()).getDocuments()
                    .stream().findFirst().orElse(null);
        }
        Owner owner = ownerDoc == null ? null : new Owner(ownerDoc.getId(), userName(ownerDoc), ownerDoc.getString("email"));
        List<ShopStaff> staff = attached.stream().filter(user -> "STAFF".equals(user.getString("role")))
                .map(user -> new ShopStaff(user.getId(), userName(user), user.getString("email"),
                        Boolean.TRUE.equals(user.getBoolean("active")) ? "ACTIVE" : "INACTIVE"))
                .sorted(Comparator.comparing(ShopStaff::name, Comparator.nullsLast(String::compareToIgnoreCase))).toList();
        return new ShopDetail(id, shop.getString("name"), shop.getString("address"), shop.getString("contactNumber"),
                shop.getString("status"), shop.getString("rejectionReason"), FirestoreSupport.dateTime(shop.get("createdAt")),
                owner, staff, documents.findMetadataForShop(id), staff.size(), countOrders(db, id),
                OwnerShopService.profileImageUrl(shop),
                Boolean.TRUE.equals(shop.getBoolean("possibleDuplicate")),
                FirestoreSupport.dateTime(shop.get("termsAcceptedAt")), shop.getString("termsVersion"));
    }

    public List<ShopHistoryEntry> history(String id) {
        DocumentSnapshot shop = FirestoreSupport.await(firebase.firestore().collection("shops").document(id).get());
        if (!shop.exists()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Shop was not found.");
        return ShopRegistrationService.historyEntries(firebase.firestore(), id, true);
    }

    public void transition(String shopId, String target, String reason, String adminId) {
        Firestore db = firebase.firestore();
        DocumentReference shop = db.collection("shops").document(shopId);
        DocumentReference history = db.collection("shopReviewHistory").document();
        DocumentReference applicantRef = null;
        String applicantUid = null;
        RegistrationNotificationService.Recipient recipient = null;
        if ("APPROVED".equals(target)) {
            DocumentSnapshot currentShop = FirestoreSupport.await(shop.get());
            if (currentShop.exists() && !"PENDING".equals(currentShop.getString("status"))) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Cannot approved a shop with status " + currentShop.getString("status") + ".");
            }
            documentPolicy.requireApprovalDocuments(documents.findMetadataForShop(shopId));
            QueryDocumentSnapshot applicant = FirestoreSupport.await(
                            db.collection("users").whereEqualTo("pendingShopId", shopId).get()).getDocuments().stream()
                    .filter(doc -> Boolean.TRUE.equals(doc.getBoolean("active")))
                    .findFirst()
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                            "No active applicant is linked to this shop application."));
            applicantRef = applicant.getReference();
            applicantUid = applicant.getString("firebaseUid");
            recipient = recipientOf(applicant);
        } else {
            QueryDocumentSnapshot applicant = FirestoreSupport.await(
                            db.collection("users").whereEqualTo("pendingShopId", shopId).get()).getDocuments().stream()
                    .findFirst().orElse(null);
            if (applicant == null) {
                applicant = FirestoreSupport.await(db.collection("users").whereEqualTo("shopId", shopId).get())
                        .getDocuments().stream()
                        .filter(doc -> "OWNER".equals(doc.getString("role"))).findFirst().orElse(null);
            }
            recipient = applicant == null ? null : recipientOf(applicant);
        }
        DocumentReference resolvedApplicant = applicantRef;
        RegistrationNotificationService.Recipient resolvedRecipient = recipient;
        String shopName = FirestoreSupport.transact(db, tx -> {
            DocumentSnapshot snapshot = FirestoreSupport.await(tx.get(shop));
            if (!snapshot.exists()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Shop was not found.");
            String current = snapshot.getString("status");
            List<String> expected = switch (target) {
                case "ACTIVE" -> List.of("DEACTIVATED");
                case "DEACTIVATED" -> List.of("ACTIVE");
                case "APPROVED" -> List.of("PENDING");
                case "REJECTED" -> List.of("PENDING", "CHANGES_REQUESTED");
                case "CHANGES_REQUESTED" -> List.of("PENDING");
                default -> throw new IllegalArgumentException("Unsupported transition target");
            };
            if (!expected.contains(current)) throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cannot " + target.toLowerCase(Locale.ROOT) + " a shop with status " + current + ".");
            DocumentSnapshot applicant = null;
            if ("APPROVED".equals(target)) {
                applicant = FirestoreSupport.await(tx.get(resolvedApplicant));
                if (!applicant.exists() || !shopId.equals(applicant.getString("pendingShopId"))
                        || !Boolean.TRUE.equals(applicant.getBoolean("active"))) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "The applicant changed while this shop was approved. Refresh and try again.");
                }
            }
            String status = "APPROVED".equals(target) ? "ACTIVE" : target;
            String action = "ACTIVE".equals(target) ? "REACTIVATED" : "APPROVED".equals(target) ? "APPROVED" : target;
            Map<String, Object> update = new HashMap<>();
            update.put("status", status);
            update.put("rejectionReason",
                    "REJECTED".equals(target) || "CHANGES_REQUESTED".equals(target) ? reason : null);
            update.put("reviewedBy", adminId);
            update.put("reviewedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            update.put("updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            if ("APPROVED".equals(target)) update.put("archivedAt", null);
            tx.update(shop, update);
            if ("APPROVED".equals(target)) {
                Map<String, Object> conversion = new HashMap<>();
                conversion.put("role", "OWNER");
                conversion.put("shopId", shopId);
                conversion.put("pendingShopId", com.google.cloud.firestore.FieldValue.delete());
                conversion.put("updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
                tx.update(resolvedApplicant, conversion);
            }
            Map<String, Object> audit = new HashMap<>();
            audit.put("shopId", shopId);
            audit.put("action", action);
            audit.put("reason", "REJECTED".equals(target) || "CHANGES_REQUESTED".equals(target) ? reason : null);
            audit.put("actedBy", adminId);
            audit.put("actedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            tx.create(history, audit);
            return snapshot.getString("name");
        });
        // Shop status and the applicant's role/shop assignment changed; drop every cached session view.
        sessionCache.invalidateAll();
        activeServiceShops.invalidate();
        if (applicantUid != null) {
            firebase.setSessionClaims(applicantUid, "OWNER", shopId);
        }
        notifications.decided(shopId, shopName, target, reason, resolvedRecipient);
    }

    private static RegistrationNotificationService.Recipient recipientOf(QueryDocumentSnapshot user) {
        String name = user.getString("displayName");
        if (name == null || name.isBlank()) name = user.getString("email");
        return new RegistrationNotificationService.Recipient(user.getString("firebaseUid"),
                user.getString("email"), name);
    }

    private static boolean contains(String value, String term) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(term);
    }

    private static int countOrders(Firestore db, String shopId) {
        return FirestoreSupport.await(db.collection("orders").whereEqualTo("shopId", shopId).get()).getDocuments().size();
    }

    /** One orders pass per page instead of one query per shop row. */
    private static Map<String, Integer> orderCounts(Firestore db) {
        Map<String, Integer> counts = new HashMap<>();
        for (QueryDocumentSnapshot order : FirestoreSupport.await(db.collection("orders").get()).getDocuments()) {
            String shopId = order.getString("shopId");
            if (shopId != null) counts.merge(shopId, 1, Integer::sum);
        }
        return counts;
    }

    private static String userName(DocumentSnapshot user) {
        String displayName = user.getString("displayName");
        return displayName == null ? user.getString("fullName") : displayName;
    }
}
