package com.spindletrack.auth;

import com.spindletrack.admin.service.RegistrationMigrationService;

import com.spindletrack.security.FirebaseAdminTokenVerifier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import com.google.api.core.ApiFutures;
import com.google.cloud.firestore.CollectionReference;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import com.google.cloud.firestore.QuerySnapshot;
import com.google.cloud.firestore.WriteResult;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class RegistrationMigrationServiceTest {

    @Test
    void dryRunReportsAffectedRecordsWithoutWriting() throws Exception {
        Fixture f = new Fixture();
        f.shop("shop-active", "Active Wash", "Manila", "ACTIVE", 14.5, 121.0, 3L);
        f.shop("shop-pending", "Pending Wash", "Makati", "PENDING", 14.4, 121.1, null);
        f.shop("shop-rejected", "Rejected Wash", "Pasig", "REJECTED", null, null, 1L);
        f.ownerWithPendingShop("shop-pending");
        f.document("shop-active", "VALID_ID");
        f.document("shop-active", "OTHER");

        RegistrationMigrationService.MigrationReport report =
                new RegistrationMigrationService(f.firebase).run(true);

        assertEquals(3, report.shopsScanned());
        assertEquals(3, report.registrationKeysBackfilled());
        assertEquals(1, report.documentCountsBackfilled());
        assertEquals(1, report.pendingShopsWithOwner());
        assertEquals(1, report.rejectedShops());
        assertEquals(1, report.legacyUnlabeledDocuments());
        assertEquals(1, report.shopsMissingCoordinates());
        verify(f.activeRef, never()).update(any(Map.class));
    }

    @Test
    void applyBackfillsOnlyMissingFields() throws Exception {
        Fixture f = new Fixture();
        f.shop("shop-active", "Active Wash", "Manila", "ACTIVE", 14.5, 121.0, null);
        f.document("shop-active", "VALID_ID");
        f.document("shop-active", "BUSINESS_PERMIT");

        RegistrationMigrationService.MigrationReport report =
                new RegistrationMigrationService(f.firebase).run(false);

        assertEquals(1, report.registrationKeysBackfilled());
        assertEquals(1, report.documentCountsBackfilled());
        ArgumentCaptor<Map<String, Object>> update = ArgumentCaptor.forClass(Map.class);
        verify(f.activeRef).update(update.capture());
        assertEquals(2L, update.getValue().get("documentCount"));
        assertTrue(String.valueOf(update.getValue().get("registrationKey")).startsWith("active wash"));
    }

    private static final class Fixture {
        final FirebaseAdminTokenVerifier firebase = mock(FirebaseAdminTokenVerifier.class);
        final Firestore db = mock(Firestore.class);
        final List<QueryDocumentSnapshot> shops = new java.util.ArrayList<>();
        final List<QueryDocumentSnapshot> users = new java.util.ArrayList<>();
        final List<QueryDocumentSnapshot> documents = new java.util.ArrayList<>();
        DocumentReference activeRef;

        Fixture() throws Exception {
            CollectionReference shopsCollection = mock(CollectionReference.class);
            CollectionReference usersCollection = mock(CollectionReference.class);
            CollectionReference documentsCollection = mock(CollectionReference.class);
            when(firebase.firestore()).thenReturn(db);
            when(db.collection("shops")).thenReturn(shopsCollection);
            when(db.collection("users")).thenReturn(usersCollection);
            when(db.collection("shopDocuments")).thenReturn(documentsCollection);
            stubList(shopsCollection, shops);
            stubList(usersCollection, users);
            stubList(documentsCollection, documents);
        }

        @SuppressWarnings("unchecked")
        private static void stubList(CollectionReference collection, List<QueryDocumentSnapshot> rows) throws Exception {
            QuerySnapshot snapshot = mock(QuerySnapshot.class);
            when(collection.get()).thenReturn(ApiFutures.immediateFuture(snapshot));
            when(snapshot.getDocuments()).thenAnswer(invocation -> List.copyOf(rows));
        }

        void shop(String id, String name, String address, String status, Double lat, Double lng, Long documentCount)
                throws Exception {
            QueryDocumentSnapshot shop = mock(QueryDocumentSnapshot.class);
            DocumentReference ref = mock(DocumentReference.class);
            when(shop.getId()).thenReturn(id);
            when(shop.getString("name")).thenReturn(name);
            when(shop.getString("address")).thenReturn(address);
            when(shop.getString("status")).thenReturn(status);
            when(shop.getDouble("latitude")).thenReturn(lat);
            when(shop.getDouble("longitude")).thenReturn(lng);
            when(shop.getLong("documentCount")).thenReturn(documentCount);
            when(shop.getReference()).thenReturn(ref);
            when(ref.update(any(Map.class))).thenReturn(ApiFutures.immediateFuture(mock(WriteResult.class)));
            if ("shop-active".equals(id)) activeRef = ref;
            shops.add(shop);
        }

        void ownerWithPendingShop(String shopId) {
            QueryDocumentSnapshot user = mock(QueryDocumentSnapshot.class);
            when(user.getString("role")).thenReturn("OWNER");
            when(user.getString("pendingShopId")).thenReturn(shopId);
            users.add(user);
        }

        void document(String shopId, String type) {
            QueryDocumentSnapshot document = mock(QueryDocumentSnapshot.class);
            when(document.getString("shopId")).thenReturn(shopId);
            when(document.getString("documentType")).thenReturn(type);
            documents.add(document);
        }
    }
}
