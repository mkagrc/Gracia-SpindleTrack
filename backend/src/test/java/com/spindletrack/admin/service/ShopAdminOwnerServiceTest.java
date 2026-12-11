package com.spindletrack.admin.service;

import com.spindletrack.common.util.OrderedTransactionFake;

import com.spindletrack.owner.service.OwnerShopService;

import com.spindletrack.welcome.service.RegistrationNotificationService;

import com.spindletrack.security.FirebaseAdminTokenVerifier;

import com.spindletrack.common.util.ShopProfileImageValidator;
import com.spindletrack.common.model.UserAccount;
import com.spindletrack.common.util.ShopDocumentPolicy;
import com.spindletrack.common.repository.ShopDocumentRepository;
import com.spindletrack.common.service.FileStorageService;
import com.spindletrack.common.service.ActiveServiceShopCache;
import com.spindletrack.common.service.NominatimReverseGeocoder;
import com.spindletrack.common.service.SessionAccountCache;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;

import com.google.api.core.ApiFutures;
import com.google.cloud.firestore.CollectionReference;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.FieldValue;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Query;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import com.google.cloud.firestore.QuerySnapshot;
import com.google.cloud.firestore.Transaction;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class ShopAdminOwnerServiceTest {
    @Test
    void rejectFromPendingUsesFirestoreTransactionAndWritesAudit() throws Exception {
        FirebaseAdminTokenVerifier firebase = mock(FirebaseAdminTokenVerifier.class);
        Firestore db = mock(Firestore.class);
        CollectionReference shops = mock(CollectionReference.class);
        CollectionReference history = mock(CollectionReference.class);
        DocumentReference shopRef = mock(DocumentReference.class);
        DocumentReference historyRef = mock(DocumentReference.class);
        Transaction tx = mock(Transaction.class);
        DocumentSnapshot snapshot = mock(DocumentSnapshot.class);
        when(firebase.firestore()).thenReturn(db);
        when(db.collection("shops")).thenReturn(shops);
        when(db.collection("shopReviewHistory")).thenReturn(history);
        when(shops.document("shop-2")).thenReturn(shopRef);
        when(history.document()).thenReturn(historyRef);
        CollectionReference users = mock(CollectionReference.class);
        Query applicantQuery = mock(Query.class);
        QuerySnapshot applicantRows = mock(QuerySnapshot.class);
        when(db.collection("users")).thenReturn(users);
        when(users.whereEqualTo("pendingShopId", "shop-2")).thenReturn(applicantQuery);
        when(applicantQuery.get()).thenReturn(ApiFutures.immediateFuture(applicantRows));
        when(applicantRows.getDocuments()).thenReturn(List.of());
        Query ownerQuery = mock(Query.class);
        QuerySnapshot ownerRows = mock(QuerySnapshot.class);
        when(users.whereEqualTo("shopId", "shop-2")).thenReturn(ownerQuery);
        when(ownerQuery.get()).thenReturn(ApiFutures.immediateFuture(ownerRows));
        when(ownerRows.getDocuments()).thenReturn(List.of());
        when(snapshot.exists()).thenReturn(true);
        when(snapshot.getString("status")).thenReturn("PENDING");
        when(tx.get(shopRef)).thenReturn(ApiFutures.immediateFuture(snapshot));
        runTransaction(db, tx);

        ActiveServiceShopCache activeServiceShops = new ActiveServiceShopCache();
        activeServiceShops.put(java.util.Set.of("stale-shop"));
        new AdminShopService(firebase, mock(ShopDocumentRepository.class), mock(ShopDocumentPolicy.class), mock(RegistrationNotificationService.class),
                new SessionAccountCache(), activeServiceShops)
                .transition("shop-2", "REJECTED", "Missing permit", "admin-99");
        assertNull(activeServiceShops.get());

        verify(tx).update(org.mockito.ArgumentMatchers.eq(shopRef), org.mockito.ArgumentMatchers.argThat(data ->
                "REJECTED".equals(data.get("status")) && "Missing permit".equals(data.get("rejectionReason"))));
        verify(tx).create(org.mockito.ArgumentMatchers.eq(historyRef), org.mockito.ArgumentMatchers.argThat(data ->
                "shop-2".equals(data.get("shopId")) && "REJECTED".equals(data.get("action"))
                        && "Missing permit".equals(data.get("reason")) && "admin-99".equals(data.get("actedBy"))));
    }

    @Test
    void invalidTransitionReturnsConflictWithoutWrites() throws Exception {
        FirebaseAdminTokenVerifier firebase = mock(FirebaseAdminTokenVerifier.class);
        Firestore db = mock(Firestore.class);
        CollectionReference shops = mock(CollectionReference.class);
        CollectionReference history = mock(CollectionReference.class);
        DocumentReference shopRef = mock(DocumentReference.class);
        DocumentReference historyRef = mock(DocumentReference.class);
        Transaction tx = mock(Transaction.class);
        DocumentSnapshot snapshot = mock(DocumentSnapshot.class);
        when(firebase.firestore()).thenReturn(db);
        when(db.collection("shops")).thenReturn(shops);
        when(db.collection("shopReviewHistory")).thenReturn(history);
        when(shops.document("shop-2")).thenReturn(shopRef);
        when(history.document()).thenReturn(historyRef);
        when(snapshot.exists()).thenReturn(true);
        when(snapshot.getString("status")).thenReturn("ACTIVE");
        when(tx.get(shopRef)).thenReturn(ApiFutures.immediateFuture(snapshot));
        when(shopRef.get()).thenReturn(ApiFutures.immediateFuture(snapshot));
        runTransaction(db, tx);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> new AdminShopService(firebase, mock(ShopDocumentRepository.class), mock(ShopDocumentPolicy.class), mock(RegistrationNotificationService.class))
                        .transition("shop-2", "APPROVED", null, "admin-99"));
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        assertEquals("Cannot approved a shop with status ACTIVE.", error.getReason());
    }

    @Test
    void ownerCannotReadAnUnlinkedShop() {
        FirebaseAdminTokenVerifier firebase = mock(FirebaseAdminTokenVerifier.class);
OwnerShopService service = new OwnerShopService(firebase, mock(FileStorageService.class), mock(ShopProfileImageValidator.class), mock(NominatimReverseGeocoder.class));        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.getMine(null));
        assertEquals(HttpStatus.FORBIDDEN, error.getStatusCode());
    }

    @Test
    void approvalReadsTheApplicantBeforeWritingAndConvertsThemToOwner() throws Exception {
        FirebaseAdminTokenVerifier firebase = mock(FirebaseAdminTokenVerifier.class);
        Firestore db = mock(Firestore.class);
        CollectionReference shops = mock(CollectionReference.class);
        CollectionReference history = mock(CollectionReference.class);
        CollectionReference users = mock(CollectionReference.class);
        DocumentReference shopRef = mock(DocumentReference.class);
        DocumentReference historyRef = mock(DocumentReference.class);
        DocumentReference applicantRef = mock(DocumentReference.class);
        when(firebase.firestore()).thenReturn(db);
        when(db.collection("shops")).thenReturn(shops);
        when(db.collection("shopReviewHistory")).thenReturn(history);
        when(db.collection("users")).thenReturn(users);
        when(shops.document("shop-2")).thenReturn(shopRef);
        when(history.document()).thenReturn(historyRef);

        DocumentSnapshot storedShop = mock(DocumentSnapshot.class);
        when(storedShop.exists()).thenReturn(true);
        when(storedShop.getString("status")).thenReturn("PENDING");
        when(shopRef.get()).thenReturn(ApiFutures.immediateFuture(storedShop));

        Query applicantQuery = mock(Query.class);
        QuerySnapshot applicantRows = mock(QuerySnapshot.class);
        QueryDocumentSnapshot applicantRow = mock(QueryDocumentSnapshot.class);
        when(users.whereEqualTo("pendingShopId", "shop-2")).thenReturn(applicantQuery);
        when(applicantQuery.get()).thenReturn(ApiFutures.immediateFuture(applicantRows));
        when(applicantRows.getDocuments()).thenReturn(List.of(applicantRow));
        when(applicantRow.getBoolean("active")).thenReturn(true);
        when(applicantRow.getString("firebaseUid")).thenReturn("uid-applicant");
        when(applicantRow.getReference()).thenReturn(applicantRef);
        when(applicantRow.getString("displayName")).thenReturn("Kim Owner");

        DocumentSnapshot transactionShop = mock(DocumentSnapshot.class);
        when(transactionShop.exists()).thenReturn(true);
        when(transactionShop.getString("status")).thenReturn("PENDING");
        when(transactionShop.getString("name")).thenReturn("Kimoom");
        DocumentSnapshot transactionApplicant = mock(DocumentSnapshot.class);
        when(transactionApplicant.exists()).thenReturn(true);
        when(transactionApplicant.getString("pendingShopId")).thenReturn("shop-2");
        when(transactionApplicant.getBoolean("active")).thenReturn(true);

        OrderedTransactionFake transaction = new OrderedTransactionFake()
                .read(shopRef, transactionShop)
                .read(applicantRef, transactionApplicant);
        runTransaction(db, transaction.transaction());

        ShopDocumentRepository documents = mock(ShopDocumentRepository.class);
        when(documents.findMetadataForShop("shop-2")).thenReturn(List.of());
        SessionAccountCache sessions = new SessionAccountCache();
        sessions.put("uid-applicant", Optional.of(new UserAccount("user-1", "uid-applicant", "Kim Owner",
                "owner@example.com", "CUSTOMER", true, null, null, null, null, Instant.now(), "shop-2")));

        new AdminShopService(firebase, documents, mock(ShopDocumentPolicy.class),
                mock(RegistrationNotificationService.class), sessions, new ActiveServiceShopCache())
                .transition("shop-2", "APPROVED", null, "admin-99");

        List<OrderedTransactionFake.Write> writes = transaction.writes();
        assertEquals(3, writes.size());
        assertEquals("update", writes.get(0).operation());
        assertSame(shopRef, writes.get(0).reference());
        assertEquals("ACTIVE", writes.get(0).data().get("status"));
        assertEquals("update", writes.get(1).operation());
        assertSame(applicantRef, writes.get(1).reference());
        assertEquals("OWNER", writes.get(1).data().get("role"));
        assertEquals("shop-2", writes.get(1).data().get("shopId"));
        assertSame(FieldValue.delete(), writes.get(1).data().get("pendingShopId"));
        assertEquals("create", writes.get(2).operation());
        assertSame(historyRef, writes.get(2).reference());
        verify(firebase).setSessionClaims("uid-applicant", "OWNER", "shop-2");
        assertNull(sessions.get("uid-applicant"));
    }

    @Test
    void transactionFakeFailsWhenACodePathReadsAfterWriting() {
        Transaction transaction = new OrderedTransactionFake().transaction();
        DocumentReference reference = mock(DocumentReference.class);
        transaction.update(reference, java.util.Map.of("status", "ACTIVE"));
        IllegalStateException error = assertThrows(IllegalStateException.class, () -> transaction.get(reference));
        assertEquals("Firestore transactions require all reads to be executed before all writes", error.getMessage());
    }

    @SuppressWarnings("unchecked")
    private static void runTransaction(Firestore db, Transaction tx) throws Exception {
        when(db.runTransaction(any(Transaction.Function.class))).thenAnswer(invocation -> {
            Transaction.Function<Object> work = invocation.getArgument(0);
            try {
                return ApiFutures.immediateFuture(work.updateCallback(tx));
            } catch (Exception exception) {
                return ApiFutures.immediateFailedFuture(exception);
            }
        });
    }
}
