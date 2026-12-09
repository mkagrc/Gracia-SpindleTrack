package com.spindletrack.admin.service;

import com.spindletrack.welcome.service.ShopRegistrationService;

import com.spindletrack.security.FirebaseAdminTokenVerifier;

import com.spindletrack.common.util.FirestoreSupport;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Idempotent, dry-run capable backfill for legacy shop-registration data.
 * Never deletes records and never changes roles or statuses: PENDING shops whose user
 * is already OWNER stay OWNER, and REJECTED shops stay REJECTED (a new application
 * archives the old record through the applicant endpoint).
 */
@Service
public class RegistrationMigrationService {
    private static final Logger log = LoggerFactory.getLogger(RegistrationMigrationService.class);

    public record MigrationReport(boolean dryRun, int shopsScanned, int registrationKeysBackfilled,
            int documentCountsBackfilled, int pendingShopsWithOwner, int rejectedShops,
            int legacyUnlabeledDocuments, int shopsMissingCoordinates, int unknownStatuses,
            List<String> notes) {}

    private final FirebaseAdminTokenVerifier firebase;

    public RegistrationMigrationService(FirebaseAdminTokenVerifier firebase) {
        this.firebase = firebase;
    }

    public MigrationReport run(boolean dryRun) {
        Firestore db = firebase.firestore();
        List<QueryDocumentSnapshot> shops = FirestoreSupport.await(db.collection("shops").get()).getDocuments();
        List<QueryDocumentSnapshot> users = FirestoreSupport.await(db.collection("users").get()).getDocuments();
        List<QueryDocumentSnapshot> documents = FirestoreSupport.await(db.collection("shopDocuments").get()).getDocuments();

        Map<String, Integer> documentCountByShop = new HashMap<>();
        int legacyUnlabeled = 0;
        for (QueryDocumentSnapshot document : documents) {
            String shopId = document.getString("shopId");
            if (shopId != null) documentCountByShop.merge(shopId, 1, Integer::sum);
            String type = document.getString("documentType");
            if (type == null || type.isBlank() || "OTHER".equals(type)) legacyUnlabeled++;
        }
        Map<String, Boolean> pendingShopOwnedByOwner = new HashMap<>();
        for (QueryDocumentSnapshot user : users) {
            String pendingShopId = user.getString("pendingShopId");
            if (pendingShopId != null && "OWNER".equals(user.getString("role"))) {
                pendingShopOwnedByOwner.put(pendingShopId, true);
            }
        }

        int keysBackfilled = 0;
        int countsBackfilled = 0;
        int pendingWithOwner = 0;
        int rejected = 0;
        int missingCoordinates = 0;
        int unknownStatuses = 0;
        for (QueryDocumentSnapshot shop : shops) {
            String status = shop.getString("status");
            if ("PENDING".equals(status) && pendingShopOwnedByOwner.containsKey(shop.getId())) pendingWithOwner++;
            if ("REJECTED".equals(status)) rejected++;
            if (shop.getDouble("latitude") == null || shop.getDouble("longitude") == null) missingCoordinates++;
            if (status == null || !List.of("PENDING", "CHANGES_REQUESTED", "ACTIVE", "REJECTED",
                    "DEACTIVATED", "WITHDRAWN").contains(status)) {
                unknownStatuses++;
            }

            Map<String, Object> update = new HashMap<>();
            String existingKey = shop.getString("registrationKey");
            if (existingKey == null || existingKey.isBlank()) {
                String name = shop.getString("name");
                String address = shop.getString("address");
                if (name != null && address != null) {
                    update.put("registrationKey", ShopRegistrationService.registrationKey(name, address));
                    keysBackfilled++;
                }
            }
            if (shop.getLong("documentCount") == null) {
                update.put("documentCount", (long) documentCountByShop.getOrDefault(shop.getId(), 0));
                countsBackfilled++;
            }
            if (!dryRun && !update.isEmpty()) {
                FirestoreSupport.await(shop.getReference().update(update));
            }
        }

        List<String> notes = new ArrayList<>();
        notes.add("Roles and statuses are untouched: PENDING shops whose user is already OWNER stay OWNER, and REJECTED shops stay REJECTED.");
        notes.add("A rejected applicant can archive the old application (POST /api/shops/mine/registration/start-new) and submit a new one.");
        notes.add("Legacy OTHER documents stay readable and are shown as Unlabeled; a resubmission must still include Valid ID and Business Permit.");
        notes.add("Shops without coordinates remain allowed but are flagged by the owner onboarding checklist.");

        MigrationReport report = new MigrationReport(dryRun, shops.size(), keysBackfilled, countsBackfilled,
                pendingWithOwner, rejected, legacyUnlabeled, missingCoordinates, unknownStatuses, List.copyOf(notes));
        log.info("registration_migration dryRun={} shops={} keysBackfilled={} documentCountsBackfilled={} "
                        + "pendingShopsWithOwner={} rejectedShops={} legacyUnlabeledDocuments={} "
                        + "shopsMissingCoordinates={} unknownStatuses={}",
                dryRun, report.shopsScanned(), keysBackfilled, countsBackfilled, pendingWithOwner, rejected,
                legacyUnlabeled, missingCoordinates, unknownStatuses);
        return report;
    }
}
