package com.spindletrack.admin.service;

import com.spindletrack.common.repository.AccountRequestRepository;
import com.spindletrack.common.repository.PresenceStore;
import com.spindletrack.common.repository.UserAccountRepository;
import com.spindletrack.common.util.FirestoreSupport;
import com.spindletrack.common.util.PresencePath;
import com.spindletrack.security.FirebaseAdminTokenVerifier;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AdminUserDirectoryService {
    private static final int PAGE_SIZE = 20;
    private static final Set<String> ROLES = Set.of("PLATFORM_ADMIN", "OWNER", "STAFF", "CUSTOMER");

    private final FirebaseAdminTokenVerifier firebase;
    private final PresenceStore presence;
    private final AccountRequestRepository requests;
    private final UserAccountRepository accounts;

    public AdminUserDirectoryService(FirebaseAdminTokenVerifier firebase, PresenceStore presence,
            AccountRequestRepository requests, UserAccountRepository accounts) {
        this.firebase = firebase;
        this.presence = presence;
        this.requests = requests;
        this.accounts = accounts;
    }

    public record UserRow(String id, String name, String email, String role, boolean online, Long lastSeen) {}
    public record UserPage(List<UserRow> content, int page, int size, long totalElements) {}
    public record UserDetail(String id, String fullName, String email, String mobileNumber, String address,
            boolean hasMapPin, String role, boolean active, boolean emailVerified,
            LocalDateTime createdAt, LocalDateTime lastSignInAt, String shopName, boolean deletionRequested) {}

    public UserPage list(String role, int page) {
        if (page < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page must be zero or greater.");
        String filter = role == null || role.isBlank() ? null : role.trim().toUpperCase(Locale.ROOT);
        if (filter != null && !ROLES.contains(filter)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown user role filter.");
        }
        Firestore db = firebase.firestore();
        List<QueryDocumentSnapshot> docs = FirestoreSupport.await(db.collection("users").get()).getDocuments();
        List<QueryDocumentSnapshot> filtered = docs.stream()
                .filter(doc -> ROLES.contains(doc.getString("role")))
                .filter(doc -> filter == null || filter.equals(doc.getString("role")))
                .sorted(Comparator.comparing(AdminUserDirectoryService::name,
                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))).toList();
        Map<String, Map<String, PresenceStore.Entry>> groups = filtered.stream().map(doc -> doc.getString("role"))
                .filter(ROLES::contains).map(PresencePath::groupForRole).distinct()
                .collect(Collectors.toMap(group -> group, presence::readGroup));
        List<UserRow> users = new ArrayList<>();
        for (QueryDocumentSnapshot doc : filtered) {
            String roleValue = doc.getString("role");
            Map<String, PresenceStore.Entry> group = groups.get(PresencePath.groupForRole(roleValue));
            PresenceStore.Entry state = group == null ? null : group.get(doc.getString("firebaseUid"));
            String email = "CUSTOMER".equals(roleValue) ? null : doc.getString("email");
            users.add(new UserRow(doc.getId(), name(doc), email, roleValue,
                    state != null && state.online(), state == null ? null : state.lastSeen()));
        }
        long start = (long) page * PAGE_SIZE;
        List<UserRow> content = start >= users.size() ? List.of()
                : users.subList((int) start, (int) Math.min(users.size(), start + PAGE_SIZE));
        return new UserPage(content, page, PAGE_SIZE, users.size());
    }

    public UserDetail detail(String userId) {
        if (userId == null || userId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User was not found.");
        }
        Firestore db = firebase.firestore();
        DocumentSnapshot doc = FirestoreSupport.await(db.collection("users").document(userId).get());
        if (!doc.exists()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User was not found.");
        String role = doc.getString("role");
        String shopId = doc.getString("shopId");
        String shopName = null;
        if (("OWNER".equals(role) || "STAFF".equals(role)) && shopId != null && !shopId.isBlank()) {
            shopName = accounts.findShopName(shopId).orElse(null);
        }
        Object latitude = doc.get("latitude");
        Object longitude = doc.get("longitude");
        return new UserDetail(
                doc.getId(),
                firstNonBlank(doc.getString("displayName"), doc.getString("fullName")),
                firstNonBlank(doc.getString("email"), doc.getString("normalizedEmail")),
                doc.getString("mobileNumber"),
                doc.getString("address"),
                latitude instanceof Number && longitude instanceof Number,
                role,
                Boolean.TRUE.equals(doc.getBoolean("active")),
                Boolean.TRUE.equals(doc.getBoolean("emailVerified")),
                FirestoreSupport.dateTime(doc.get("createdAt")),
                FirestoreSupport.dateTime(doc.get("lastLoginAt")),
                shopName,
                requests.find(userId).map(request -> "PENDING".equals(request.status())).orElse(false));
    }

    private static String name(DocumentSnapshot doc) {
        String value = doc.getString("displayName");
        return value == null ? doc.getString("fullName") : value;
    }

    private static String firstNonBlank(String first, String fallback) {
        return first == null || first.isBlank() ? fallback : first;
    }
}
