package com.spindletrack.admin.service;

import com.spindletrack.common.repository.AccountRequestRepository;
import com.spindletrack.common.repository.AccountRequestRepository.AccountRequestRecord;
import com.spindletrack.common.repository.PresenceStore;
import com.spindletrack.common.repository.UserAccountRepository;
import com.spindletrack.security.FirebaseAdminTokenVerifier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.google.api.core.ApiFutures;
import com.google.cloud.Timestamp;
import com.google.cloud.firestore.CollectionReference;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import com.google.cloud.firestore.QuerySnapshot;
import org.junit.jupiter.api.Test;

class AdminUserDirectoryServiceTest {
    private static AdminUserDirectoryService service(FirebaseAdminTokenVerifier firebase, PresenceStore presence,
            AccountRequestRepository requests, UserAccountRepository accounts) {
        return new AdminUserDirectoryService(firebase, presence, requests, accounts);
    }

    private static DocumentSnapshot userDocument(String id) throws Exception {
        DocumentSnapshot doc = mock(DocumentSnapshot.class);
        when(doc.exists()).thenReturn(true);
        when(doc.getId()).thenReturn(id);
        return doc;
    }

    private static DocumentReference document(Firestore db, CollectionReference users, String id) throws Exception {
        DocumentReference reference = mock(DocumentReference.class);
        when(db.collection("users")).thenReturn(users);
        when(users.document(id)).thenReturn(reference);
        return reference;
    }

    @Test
    void detailReturnsOnlyTheProfileFieldsTheAdminNeeds() throws Exception {
        FirebaseAdminTokenVerifier firebase = mock(FirebaseAdminTokenVerifier.class);
        AccountRequestRepository requests = mock(AccountRequestRepository.class);
        UserAccountRepository accounts = mock(UserAccountRepository.class);
        Firestore db = mock(Firestore.class);
        CollectionReference users = mock(CollectionReference.class);
        DocumentSnapshot doc = userDocument("user-1");
        when(firebase.firestore()).thenReturn(db);
        when(document(db, users, "user-1").get()).thenReturn(ApiFutures.immediateFuture(doc));
        when(doc.getString("displayName")).thenReturn("Ana Cruz");
        when(doc.getString("email")).thenReturn("ana@example.com");
        when(doc.getString("mobileNumber")).thenReturn("09171234567");
        when(doc.getString("address")).thenReturn("12 Mabini Street");
        when(doc.get("latitude")).thenReturn(10.3157);
        when(doc.get("longitude")).thenReturn(123.8854);
        when(doc.getString("role")).thenReturn("OWNER");
        when(doc.getString("shopId")).thenReturn("shop-1");
        when(doc.getBoolean("active")).thenReturn(true);
        when(doc.getBoolean("emailVerified")).thenReturn(true);
        LocalDateTime created = LocalDateTime.of(2026, 1, 2, 8, 30);
        LocalDateTime signedIn = LocalDateTime.of(2026, 2, 3, 9, 45);
        when(doc.get("createdAt")).thenReturn(Timestamp.of(Date.from(created.toInstant(ZoneOffset.UTC))));
        when(doc.get("lastLoginAt")).thenReturn(Timestamp.of(Date.from(signedIn.toInstant(ZoneOffset.UTC))));
        when(accounts.findShopName("shop-1")).thenReturn(Optional.of("Spin Laundry"));
        when(requests.find("user-1")).thenReturn(Optional.of(new AccountRequestRecord(
                "user-1", "DELETE", "PENDING", "Moving away", null, "Ana Cruz", "ana@example.com",
                "OWNER", "uid-1", null, null, null)));

        AdminUserDirectoryService.UserDetail detail = service(firebase, mock(PresenceStore.class), requests, accounts)
                .detail("user-1");

        assertEquals("user-1", detail.id());
        assertEquals("Ana Cruz", detail.fullName());
        assertEquals("ana@example.com", detail.email());
        assertEquals("09171234567", detail.mobileNumber());
        assertEquals("12 Mabini Street", detail.address());
        assertTrue(detail.hasMapPin());
        assertEquals("OWNER", detail.role());
        assertTrue(detail.active());
        assertTrue(detail.emailVerified());
        assertEquals(created, detail.createdAt());
        assertEquals(signedIn, detail.lastSignInAt());
        assertEquals("Spin Laundry", detail.shopName());
        assertTrue(detail.deletionRequested());
        for (var component : detail.getClass().getRecordComponents()) {
            String name = component.getName().toLowerCase();
            assertFalse(name.contains("latitude") || name.contains("longitude") || name.contains("password")
                    || name.contains("token") || name.contains("firebaseuid") || name.contains("normalizedemail"),
                    "detail must not expose " + name);
        }
    }

    @Test
    void detailLeavesMissingValuesEmptyForTheAdminUi() throws Exception {
        FirebaseAdminTokenVerifier firebase = mock(FirebaseAdminTokenVerifier.class);
        AccountRequestRepository requests = mock(AccountRequestRepository.class);
        UserAccountRepository accounts = mock(UserAccountRepository.class);
        Firestore db = mock(Firestore.class);
        CollectionReference users = mock(CollectionReference.class);
        DocumentSnapshot doc = userDocument("user-2");
        when(firebase.firestore()).thenReturn(db);
        when(document(db, users, "user-2").get()).thenReturn(ApiFutures.immediateFuture(doc));
        when(doc.getString("role")).thenReturn("CUSTOMER");
        when(requests.find("user-2")).thenReturn(Optional.empty());

        AdminUserDirectoryService.UserDetail detail = service(firebase, mock(PresenceStore.class), requests, accounts)
                .detail("user-2");

        assertEquals("CUSTOMER", detail.role());
        assertNull(detail.fullName());
        assertNull(detail.email());
        assertNull(detail.mobileNumber());
        assertNull(detail.address());
        assertFalse(detail.hasMapPin());
        assertFalse(detail.active());
        assertFalse(detail.emailVerified());
        assertNull(detail.createdAt());
        assertNull(detail.lastSignInAt());
        assertNull(detail.shopName());
        assertFalse(detail.deletionRequested());
    }

    @Test
    void listReturnsRowIdsAndStillHidesCustomerEmail() throws Exception {
        FirebaseAdminTokenVerifier firebase = mock(FirebaseAdminTokenVerifier.class);
        PresenceStore presence = mock(PresenceStore.class);
        Firestore db = mock(Firestore.class);
        CollectionReference users = mock(CollectionReference.class);
        QuerySnapshot snapshot = mock(QuerySnapshot.class);
        QueryDocumentSnapshot owner = mock(QueryDocumentSnapshot.class);
        QueryDocumentSnapshot customer = mock(QueryDocumentSnapshot.class);
        when(firebase.firestore()).thenReturn(db);
        when(db.collection("users")).thenReturn(users);
        when(users.get()).thenReturn(ApiFutures.immediateFuture(snapshot));
        when(snapshot.getDocuments()).thenReturn(List.of(customer, owner));
        when(owner.getId()).thenReturn("owner-1");
        when(owner.getString("role")).thenReturn("OWNER");
        when(owner.getString("displayName")).thenReturn("Ana Owner");
        when(owner.getString("email")).thenReturn("owner@example.com");
        when(owner.getString("firebaseUid")).thenReturn("uid-owner");
        when(customer.getId()).thenReturn("customer-1");
        when(customer.getString("role")).thenReturn("CUSTOMER");
        when(customer.getString("displayName")).thenReturn("Zed Customer");
        when(customer.getString("email")).thenReturn("private@example.com");
        when(customer.getString("firebaseUid")).thenReturn("uid-customer");
        when(presence.readGroup("owners")).thenReturn(Map.of("uid-owner", new PresenceStore.Entry(true, 1234L, "shop-A")));
        when(presence.readGroup("customers")).thenReturn(Map.of("uid-customer", new PresenceStore.Entry(false, 5678L, null)));

        AdminUserDirectoryService.UserPage page = service(firebase, presence, mock(AccountRequestRepository.class),
                mock(UserAccountRepository.class)).list(null, 0);

        assertEquals(2, page.totalElements());
        assertEquals("owner-1", page.content().get(0).id());
        assertEquals("owner@example.com", page.content().get(0).email());
        assertTrue(page.content().get(0).online());
        assertEquals("customer-1", page.content().get(1).id());
        assertNull(page.content().get(1).email());
        assertFalse(page.content().get(1).online());
    }
}
