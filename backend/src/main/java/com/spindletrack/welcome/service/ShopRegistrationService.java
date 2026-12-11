package com.spindletrack.welcome.service;

import com.spindletrack.welcome.dto.ShopRegistrationResponse;
import com.spindletrack.welcome.dto.ShopRegistrationRequest;
import com.spindletrack.welcome.dto.ShopRegistrationStatusResponse;
import com.spindletrack.owner.service.OwnerShopService;

import com.spindletrack.security.FirebaseAdminTokenVerifier;

import com.spindletrack.common.exception.FileStorageConfigurationException;
import com.spindletrack.common.model.UserAccount;
import com.spindletrack.common.util.ShopDocumentPolicy;
import com.spindletrack.common.dto.ValidatedShopDocument;
import com.spindletrack.common.util.ShopDocumentAccessPolicy;
import com.spindletrack.common.repository.ShopDocumentRepository;
import com.spindletrack.common.dto.ShopHistoryEntry;
import com.spindletrack.common.repository.UserAccountRepository;
import com.spindletrack.common.service.FileStorageService;
import com.spindletrack.common.model.ShopDocumentRecord;
import com.spindletrack.common.util.FirestoreSupport;
import com.spindletrack.common.dto.ShopDocumentMetadata;
import com.spindletrack.common.dto.ShopDocumentDownload;
import com.spindletrack.common.dto.ShopDocumentCreate;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ShopRegistrationService {
    private final FirebaseAdminTokenVerifier firebase;
    private final UserAccountRepository users;
    private final ShopRegistrationEligibility eligibility;
    private final ShopDocumentRepository documents;
    private final ShopDocumentPolicy documentPolicy;
    private final FileStorageService fileStorage;
    private final ShopDocumentAccessPolicy documentAccess;
    private final RegistrationNotificationService notifications;

    public ShopRegistrationService(
            FirebaseAdminTokenVerifier firebase,
            UserAccountRepository users,
            ShopRegistrationEligibility eligibility,
            ShopDocumentRepository documents,
            ShopDocumentPolicy documentPolicy,
            FileStorageService fileStorage,
            ShopDocumentAccessPolicy documentAccess,
            RegistrationNotificationService notifications) {
        this.firebase = firebase;
        this.users = users;
        this.eligibility = eligibility;
        this.documents = documents;
        this.documentPolicy = documentPolicy;
        this.fileStorage = fileStorage;
        this.documentAccess = documentAccess;
        this.notifications = notifications;
    }

    public ShopRegistrationResponse register(
            String firebaseUid, ShopRegistrationRequest request, List<MultipartFile> documentFiles,
            List<String> documentTypes) {
        List<ValidatedShopDocument> uploads = documentPolicy.validateInitial(documentFiles, documentTypes);
        UserAccount account = users.findByFirebaseUid(firebaseUid)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in before registering your shop."));
        if (!account.active()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account is inactive.");
        eligibility.requireEligible(account);

        String name = request.shopName().trim();
        String address = request.address().trim();
        String registrationKey = registrationKey(name, address);
        boolean possibleDuplicate = requireNoDuplicate(name, address, null);

        List<StoredUpload> stored = storeDocuments(uploads);
        boolean committed = false;
        try {
            Firestore db = firebase.firestore();
            DocumentReference userRef = db.collection("users").document(account.id());
            DocumentReference shopRef = db.collection("shops").document();
            DocumentReference historyRef = db.collection("shopReviewHistory").document();
            List<DocumentReference> documentRefs = stored.stream().map(ignored -> db.collection("shopDocuments").document()).toList();
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            String contactNumber = request.contactNumber().trim();
            String municipality = OwnerShopService.normalizeOptionalText(request.municipality());
            String province = OwnerShopService.normalizeOptionalText(request.province());
            FirestoreSupport.transact(db, tx -> {
                DocumentSnapshot current = FirestoreSupport.await(tx.get(userRef));
                if (!current.exists() || !firebaseUid.equals(current.getString("firebaseUid"))
                        || !Boolean.TRUE.equals(current.getBoolean("active"))) {
                    throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in before registering your shop.");
                }
                if (!"CUSTOMER".equals(current.getString("role")) || current.getString("shopId") != null
                        || current.getString("pendingShopId") != null) {
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Please use another account.");
                }
                tx.create(shopRef, shopData(shopRef.getId(), request, name, address, contactNumber, municipality, province,
                        "PENDING", null, stored.size(), registrationKey, possibleDuplicate));
                tx.update(userRef, Map.of("pendingShopId", shopRef.getId(), "updatedAt",
                        com.google.cloud.firestore.FieldValue.serverTimestamp()));
                tx.create(historyRef, historyData(shopRef.getId(), "SUBMITTED", null, account.id()));
                for (int i = 0; i < stored.size(); i++) {
                    tx.create(documentRefs.get(i), documentData(shopRef.getId(), account.id(), stored.get(i)));
                }
                return null;
            });
            committed = true;
            users.invalidateSession(account.firebaseUid());
            notifications.submitted(shopRef.getId(), name,
                    new RegistrationNotificationService.Recipient(account.firebaseUid(), account.email(), account.fullName()));
            return new ShopRegistrationResponse(shopRef.getId(), name, "PENDING",
                    "Shop registration and verification documents submitted. Waiting for approval.");
        } finally {
            if (!committed) deleteStored(stored);
        }
    }

    public ShopRegistrationResponse resubmit(
            String firebaseUid, ShopRegistrationRequest request, List<MultipartFile> documentFiles,
            List<String> documentTypes) {
        UserAccount account = requireApplicant(firebaseUid);
        String shopId = applicationShopId(account);
        DocumentSnapshot existingShop = FirestoreSupport.await(
                firebase.firestore().collection("shops").document(shopId).get());
        if (!existingShop.exists()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No shop registration was found.");
        List<ShopDocumentMetadata> existingDocuments = documents.findMetadataForShop(shopId);
        List<ValidatedShopDocument> uploads = documentPolicy.validateResubmission(
                existingShop.getString("status"), existingDocuments, documentFiles, documentTypes);
        String name = request.shopName().trim();
        String address = request.address().trim();
        String registrationKey = registrationKey(name, address);
        boolean possibleDuplicate = requireNoDuplicate(name, address, shopId);
        List<StoredUpload> stored = storeDocuments(uploads);
        boolean committed = false;
        try {
            Firestore db = firebase.firestore();
            DocumentReference userRef = db.collection("users").document(account.id());
            DocumentReference shopRef = db.collection("shops").document(shopId);
            DocumentReference historyRef = db.collection("shopReviewHistory").document();
            List<DocumentReference> documentRefs = stored.stream().map(ignored -> db.collection("shopDocuments").document()).toList();
            String contactNumber = request.contactNumber().trim();
            String municipality = OwnerShopService.normalizeOptionalText(request.municipality());
            String province = OwnerShopService.normalizeOptionalText(request.province());
            String description = OwnerShopService.normalizeOptionalText(request.description());
            String businessEmail = request.businessEmail().trim();
            String ownerFullName = request.ownerFullName().trim();
            FirestoreSupport.transact(db, tx -> {
                DocumentSnapshot user = FirestoreSupport.await(tx.get(userRef));
                DocumentSnapshot shop = FirestoreSupport.await(tx.get(shopRef));
                if (!user.exists() || !firebaseUid.equals(user.getString("firebaseUid"))
                        || !account.id().equals(user.getId()) || !shopId.equals(linkedShopId(user))) {
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the applicant can change this registration.");
                }
                if (!shop.exists()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No shop registration was found.");
                String currentStatus = shop.getString("status");
                if (!"REJECTED".equals(currentStatus) && !"CHANGES_REQUESTED".equals(currentStatus)) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "The shop status changed. Refresh the registration before resubmitting.");
                }
                long count = shop.getLong("documentCount") == null ? 0 : shop.getLong("documentCount");
                if (count + stored.size() > ShopDocumentPolicy.MAX_FILES_PER_REGISTRATION) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A shop registration can have no more than five verification documents.");
                }
                if (count + stored.size() < 1) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "A resubmission must include at least one verification document.");
                Map<String, Object> update = new HashMap<>();
                update.put("name", name);
                update.put("address", address);
                update.put("contactNumber", contactNumber);
                update.put("municipality", municipality);
                update.put("province", province);
                update.put("businessType", request.businessType());
                update.put("description", description);
                update.put("businessEmail", businessEmail);
                update.put("latitude", request.latitude());
                update.put("longitude", request.longitude());
                update.put("ownerFullName", ownerFullName);
                update.put("registrationKey", registrationKey);
                update.put("possibleDuplicate", possibleDuplicate);
                update.put("status", "PENDING");
                update.put("rejectionReason", null);
                update.put("reviewedBy", null);
                update.put("reviewedAt", null);
                update.put("documentCount", count + stored.size());
                update.put("updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
                tx.update(shopRef, update);
                tx.create(historyRef, historyData(shopId, "RESUBMITTED", shop.getString("rejectionReason"), account.id()));
                for (int i = 0; i < stored.size(); i++) {
                    tx.create(documentRefs.get(i), documentData(shopId, account.id(), stored.get(i)));
                }
                return null;
            });
            committed = true;
            users.invalidateSession(account.firebaseUid());
            notifications.resubmitted(shopId, name,
                    new RegistrationNotificationService.Recipient(account.firebaseUid(), account.email(), account.fullName()));
            return new ShopRegistrationResponse(shopId, name, "PENDING", "Shop registration resubmitted for review.");
        } finally {
            if (!committed) deleteStored(stored);
        }
    }

    public void withdraw(String firebaseUid) {
        UserAccount account = requireApplicant(firebaseUid);
        String shopId = applicationShopId(account);
        Firestore db = firebase.firestore();
        DocumentReference userRef = db.collection("users").document(account.id());
        DocumentReference shopRef = db.collection("shops").document(shopId);
        DocumentReference historyRef = db.collection("shopReviewHistory").document();
        FirestoreSupport.transact(db, tx -> {
            DocumentSnapshot user = FirestoreSupport.await(tx.get(userRef));
            DocumentSnapshot shop = FirestoreSupport.await(tx.get(shopRef));
            if (!user.exists() || !firebaseUid.equals(user.getString("firebaseUid")) || !shopId.equals(linkedShopId(user))) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the applicant can withdraw this registration.");
            }
            if (!shop.exists()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No shop registration was found.");
            String currentStatus = shop.getString("status");
            if (!List.of("PENDING", "REJECTED", "CHANGES_REQUESTED").contains(currentStatus)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "This registration can no longer be withdrawn.");
            }
            Map<String, Object> update = new HashMap<>();
            update.put("status", "WITHDRAWN");
            update.put("archivedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            update.put("updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            tx.update(shopRef, update);
            tx.update(userRef, Map.of("pendingShopId", com.google.cloud.firestore.FieldValue.delete(),
                    "updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp()));
            tx.create(historyRef, historyData(shopId, "WITHDRAWN", null, account.id()));
            return null;
        });
        users.invalidateSession(account.firebaseUid());
    }

    public void startNewApplication(String firebaseUid) {
        UserAccount account = requireApplicant(firebaseUid);
        String shopId = applicationShopId(account);
        Firestore db = firebase.firestore();
        DocumentReference userRef = db.collection("users").document(account.id());
        DocumentReference shopRef = db.collection("shops").document(shopId);
        DocumentReference historyRef = db.collection("shopReviewHistory").document();
        FirestoreSupport.transact(db, tx -> {
            DocumentSnapshot user = FirestoreSupport.await(tx.get(userRef));
            DocumentSnapshot shop = FirestoreSupport.await(tx.get(shopRef));
            if (!user.exists() || !firebaseUid.equals(user.getString("firebaseUid")) || !shopId.equals(linkedShopId(user))) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the applicant can start a new application.");
            }
            if (!shop.exists()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No shop registration was found.");
            if (!"REJECTED".equals(shop.getString("status"))) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Only a rejected application can be archived for a new application.");
            }
            Map<String, Object> update = new HashMap<>();
            update.put("archivedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            update.put("updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            tx.update(shopRef, update);
            tx.update(userRef, Map.of("pendingShopId", com.google.cloud.firestore.FieldValue.delete(),
                    "updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp()));
            tx.create(historyRef, historyData(shopId, "REAPPLIED", null, account.id()));
            return null;
        });
        users.invalidateSession(account.firebaseUid());
    }

    public ShopRegistrationStatusResponse findMine(String firebaseUid) {
        UserAccount account = requireApplicant(firebaseUid);
        String shopId = applicationShopId(account);
        DocumentSnapshot shop = FirestoreSupport.await(firebase.firestore().collection("shops").document(shopId).get());
        if (!shop.exists()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No shop registration was found.");
        return new ShopRegistrationStatusResponse(shop.getId(), shop.getString("name"), shop.getString("address"),
                shop.getString("contactNumber"), shop.getString("municipality"), shop.getString("province"),
                shop.getString("status"), shop.getString("rejectionReason"),
                FirestoreSupport.dateTime(shop.get("createdAt")), documents.findMetadataForShop(shop.getId()),
                shop.getString("businessType"), shop.getString("description"), shop.getString("businessEmail"),
                shop.getDouble("latitude"), shop.getDouble("longitude"), shop.getString("ownerFullName"),
                FirestoreSupport.dateTime(shop.get("termsAcceptedAt")), shop.getString("termsVersion"));
    }

    public void deleteRejectedDocument(String firebaseUid, String documentId) {
        UserAccount account = requireApplicant(firebaseUid);
        String shopId = applicationShopId(account);
        String status = account.shopStatus();
        if (account.pendingShopId() != null) {
            DocumentSnapshot shop = FirestoreSupport.await(firebase.firestore().collection("shops").document(shopId).get());
            if (!shop.exists()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No shop registration was found.");
            status = shop.getString("status");
        }
        documentPolicy.requireRejectedForDocumentEdit(status);
        ShopDocumentRecord document = documents.findById(documentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document was not found."));
        if (!shopId.equals(document.shopId()) || !account.id().equals(document.uploadedBy())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only edit documents you uploaded for your rejected shop.");
        }
        if (!documents.delete(shopId, documentId, account.id())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Document was not found.");
        }
        deleteQuietly(document.storedFilename());
    }

    public ShopDocumentMetadata replaceDocument(
            String firebaseUid, String documentId, MultipartFile file, String documentType) {
        UserAccount account = requireApplicant(firebaseUid);
        String shopId = applicationShopId(account);
        ShopDocumentRecord document = documents.findById(documentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document was not found."));
        if (!shopId.equals(document.shopId()) || !account.id().equals(document.uploadedBy())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only edit documents you uploaded for your shop.");
        }
        String status = account.shopStatus();
        if (account.pendingShopId() != null) {
            DocumentSnapshot shop = FirestoreSupport.await(firebase.firestore().collection("shops").document(shopId).get());
            if (!shop.exists()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No shop registration was found.");
            status = shop.getString("status");
        }
        documentPolicy.requireRejectedForDocumentEdit(status);
        ValidatedShopDocument validated = documentPolicy.validateReplacement(document.metadata(), file, documentType);
        StoredUpload stored = storeDocuments(List.of(validated)).get(0);
        boolean committed = false;
        try {
            committed = documents.replace(shopId, documentId, account.id(), storedCreate(account.id(), stored));
            if (!committed) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "The shop status changed. Refresh the registration before replacing documents.");
            }
        } finally {
            if (!committed) deleteQuietly(stored.filename());
        }
        FirestoreSupport.await(firebase.firestore().collection("shopReviewHistory").document().create(
                historyData(shopId, "DOCUMENT_REPLACED",
                        "Replaced " + document.originalFilename() + " with " + validated.originalFilename(), account.id())));
        deleteQuietly(document.storedFilename());
        return documents.findById(documentId).map(ShopDocumentRecord::metadata)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document was not found."));
    }

    public ShopDocumentDownload openDocument(String documentId, String requesterId, String role) {
        ShopDocumentRecord document = documents.findById(documentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document was not found."));
        if ("OWNER".equals(role)) {
            UserAccount owner = users.findByFirebaseUid(requesterId)
                    .filter(UserAccount::active)
                    .filter(account -> "OWNER".equals(account.role()))
                    .filter(account -> account.shopId() != null && account.shopId().equals(document.shopId()))
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                            "You can only open verification documents for your own shop."));
            documentAccess.requireCanOpen(role, owner.id(), document.uploadedBy());
        } else if ("CUSTOMER".equals(role)) {
            UserAccount applicant = users.findByFirebaseUid(requesterId)
                    .filter(UserAccount::active)
                    .filter(account -> "CUSTOMER".equals(account.role()))
                    .filter(account -> document.shopId().equals(account.pendingShopId()))
                    .filter(account -> account.id().equals(document.uploadedBy()))
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                            "You can only open verification documents for your own application."));
            documentAccess.requireCanOpen("OWNER", applicant.id(), document.uploadedBy());
        } else {
            documentAccess.requireCanOpen(role, requesterId, document.uploadedBy());
        }
        try {
            InputStream content = fileStorage.open(document.storedFilename());
            return new ShopDocumentDownload(content, document.originalFilename(), document.contentType(), document.sizeBytes());
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "The private verification document is unavailable.");
        }
    }

    private UserAccount requireApplicant(String firebaseUid) {
        UserAccount account = users.findByFirebaseUid(firebaseUid)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in before editing your shop registration."));
        if (!account.active()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account is inactive.");
        if (applicationShopId(account) == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No shop application is linked to this account.");
        }
        return account;
    }

    private static String applicationShopId(UserAccount account) {
        if (account.pendingShopId() != null) return account.pendingShopId();
        return "OWNER".equals(account.role()) ? account.shopId() : null;
    }

    private static String linkedShopId(DocumentSnapshot user) {
        String pending = user.getString("pendingShopId");
        return pending != null ? pending : user.getString("shopId");
    }

    public static List<ShopHistoryEntry> historyEntries(Firestore db, String shopId, boolean includeActor) {
        return FirestoreSupport.await(db.collection("shopReviewHistory").whereEqualTo("shopId", shopId).get())
                .getDocuments().stream()
                .map(doc -> new ShopHistoryEntry(doc.getId(), doc.getString("action"), doc.getString("reason"),
                        includeActor ? doc.getString("actedBy") : null,
                        FirestoreSupport.dateTime(doc.get("actedAt"))))
                .sorted(java.util.Comparator.comparing(ShopHistoryEntry::actedAt,
                        java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())))
                .toList();
    }

    public List<ShopHistoryEntry> findHistory(String firebaseUid) {
        UserAccount account = requireApplicant(firebaseUid);
        return historyEntries(firebase.firestore(), applicationShopId(account), false);
    }

    public static String registrationKey(String name, String address) {
        return nameKey(name) + "|" + nameKey(address);
    }

    public static String nameKey(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }

    private boolean requireNoDuplicate(String name, String address, String excludedShopId) {
        String currentKey = registrationKey(name, address);
        String currentName = nameKey(name);
        String currentAddress = nameKey(address);
        boolean possibleDuplicate = false;
        for (QueryDocumentSnapshot shop : FirestoreSupport.await(
                firebase.firestore().collection("shops").get()).getDocuments()) {
            if (shop.getId().equals(excludedShopId)) continue;
            if (!List.of("PENDING", "CHANGES_REQUESTED", "ACTIVE", "DEACTIVATED")
                    .contains(shop.getString("status"))) continue;
            String existingKey = shop.getString("registrationKey");
            String existingName = nameKey(shop.getString("name"));
            boolean sameKey = existingKey != null
                    ? currentKey.equals(existingKey)
                    : currentName.equals(existingName) && currentAddress.equals(nameKey(shop.getString("address")));
            if (sameKey) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "A shop with the same name and address is already registered or pending review.");
            }
            if (!currentName.isEmpty() && currentName.equals(existingName)) {
                possibleDuplicate = true;
            }
        }
        return possibleDuplicate;
    }

    private List<StoredUpload> storeDocuments(List<ValidatedShopDocument> uploads) {
        List<StoredUpload> stored = new ArrayList<>();
        try {
            for (ValidatedShopDocument upload : uploads) {
                try (InputStream input = upload.file().getInputStream()) {
                    String filename = fileStorage.store(input, upload.type().extension());
                    stored.add(new StoredUpload(upload, filename));
                } catch (FileStorageConfigurationException exception) {
                    throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                            "Private document storage is not configured. Set FILE_STORAGE_PATH to an absolute folder outside the repository.");
                } catch (IOException exception) {
                    throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "A verification document could not be stored.");
                }
            }
            return List.copyOf(stored);
        } catch (RuntimeException exception) {
            deleteStored(stored);
            throw exception;
        }
    }

    private static Map<String, Object> shopData(String shopId, ShopRegistrationRequest request, String name,
            String address, String contactNumber, String municipality, String province, String status,
            String reason, int documentCount, String registrationKey, boolean possibleDuplicate) {
        Map<String, Object> data = new HashMap<>();
        data.put("shopId", shopId);
        data.put("name", name);
        data.put("address", address);
        data.put("contactNumber", contactNumber);
        data.put("municipality", municipality);
        data.put("province", province);
        data.put("businessType", request.businessType());
        data.put("description", OwnerShopService.normalizeOptionalText(request.description()));
        data.put("businessEmail", request.businessEmail().trim());
        data.put("latitude", request.latitude());
        data.put("longitude", request.longitude());
        data.put("ownerFullName", request.ownerFullName().trim());
        data.put("termsAcceptedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
        data.put("termsVersion", request.termsVersion());
        data.put("status", status);
        data.put("rejectionReason", reason);
        data.put("registrationKey", registrationKey);
        data.put("possibleDuplicate", possibleDuplicate);
        data.put("reviewedBy", null);
        data.put("reviewedAt", null);
        data.put("documentCount", documentCount);
        data.put("archivedAt", null);
        data.put("createdAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
        data.put("updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
        return data;
    }

    private static Map<String, Object> historyData(String shopId, String action, String reason, String actedBy) {
        Map<String, Object> data = new HashMap<>();
        data.put("shopId", shopId);
        data.put("action", action);
        data.put("reason", reason);
        data.put("actedBy", actedBy);
        data.put("actedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
        return data;
    }

    private static Map<String, Object> documentData(String shopId, String uploadedBy, StoredUpload stored) {
        Map<String, Object> data = new HashMap<>();
        data.put("shopId", shopId);
        data.put("documentType", stored.upload().category().name());
        data.put("originalFilename", stored.upload().originalFilename());
        data.put("storedFilename", stored.filename());
        data.put("contentType", stored.upload().type().contentType());
        data.put("sizeBytes", stored.upload().sizeBytes());
        data.put("uploadedBy", uploadedBy);
        data.put("uploadedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
        return data;
    }

    private static ShopDocumentCreate storedCreate(String uploadedBy, StoredUpload stored) {
        return new ShopDocumentCreate(stored.upload().category().name(), stored.upload().originalFilename(),
                stored.filename(), stored.upload().type().contentType(), stored.upload().sizeBytes(), uploadedBy);
    }

    private void deleteStored(List<StoredUpload> stored) {
        stored.forEach(item -> deleteQuietly(item.filename()));
    }

    private void deleteQuietly(String filename) {
        try { fileStorage.delete(filename); } catch (IOException ignored) { }
    }

    private record StoredUpload(ValidatedShopDocument upload, String filename) {}
}
