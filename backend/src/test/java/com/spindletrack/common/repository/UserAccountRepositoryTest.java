package com.spindletrack.common.repository;

import com.spindletrack.security.FirebaseAdminTokenVerifier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import com.google.api.core.ApiFutures;
import com.google.cloud.firestore.CollectionReference;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Transaction;
import com.spindletrack.common.util.OrderedTransactionFake;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class UserAccountRepositoryTest {
    @Test
    void firstSignInStoresTheRequestedUserFieldsAndCreatesBothIdentityLookups() {
        Fixture fixture = new Fixture();
        when(fixture.lookups.document(anyString())).thenReturn(fixture.uidRef, fixture.emailRef);
        fixture.tx.read(fixture.uidRef, fixture.snapshot(false))
                .read(fixture.emailRef, fixture.snapshot(false));

        new UserAccountRepository(fixture.firebase)
                .insertFirebaseUser("uid-5", "New User", " New@Example.com ", "CUSTOMER");

        List<OrderedTransactionFake.Write> writes = fixture.tx.writes();
        assertEquals(3, writes.size());
        assertEquals("create", writes.get(0).operation());
        assertSame(fixture.newUserRef, writes.get(0).reference());
        Map<String, Object> user = writes.get(0).data();
        assertEquals("New User", user.get("displayName"));
        assertEquals("New@Example.com", user.get("email"));
        assertEquals("new@example.com", user.get("normalizedEmail"));
        assertEquals("CUSTOMER", user.get("role"));
        assertTrue(user.containsKey("createdAt") && user.containsKey("lastLoginAt"));
        assertEquals("create", writes.get(1).operation());
        assertSame(fixture.uidRef, writes.get(1).reference());
        assertEquals(Map.of("userId", "auto-user-id"), writes.get(1).data());
        assertEquals("create", writes.get(2).operation());
        assertSame(fixture.emailRef, writes.get(2).reference());
        assertEquals(Map.of("userId", "auto-user-id"), writes.get(2).data());
    }

    @Test
    void danglingEmailPointerIsReclaimedAndSignupSucceeds() {
        Fixture fixture = new Fixture();
        when(fixture.lookups.document(anyString())).thenReturn(fixture.uidRef, fixture.emailRef);
        fixture.tx.read(fixture.uidRef, fixture.snapshot(false))
                .read(fixture.emailRef, fixture.snapshot(true, "userId", "deleted-user"));
        fixture.targetUser("deleted-user", null);

        new UserAccountRepository(fixture.firebase)
                .insertFirebaseUser("uid-new", "Returning Customer", "customer@example.com", "CUSTOMER");

        List<OrderedTransactionFake.Write> writes = fixture.tx.writes();
        assertEquals(4, writes.size());
        assertEquals("delete", writes.get(0).operation());
        assertSame(fixture.emailRef, writes.get(0).reference());
        assertEquals("create", writes.get(1).operation());
        assertSame(fixture.newUserRef, writes.get(1).reference());
        assertEquals("create", writes.get(2).operation());
        assertSame(fixture.uidRef, writes.get(2).reference());
        assertEquals("create", writes.get(3).operation());
        assertSame(fixture.emailRef, writes.get(3).reference());
        assertEquals(Map.of("userId", "auto-user-id"), writes.get(3).data());
    }

    @Test
    void danglingUidPointerIsReclaimedAndSignupSucceeds() {
        Fixture fixture = new Fixture();
        when(fixture.lookups.document(anyString())).thenReturn(fixture.uidRef, fixture.emailRef);
        fixture.tx.read(fixture.uidRef, fixture.snapshot(true, "userId", "deleted-uid-user"))
                .read(fixture.emailRef, fixture.snapshot(false));
        fixture.targetUser("deleted-uid-user", null);

        new UserAccountRepository(fixture.firebase)
                .insertFirebaseUser("uid-new", "Returning Customer", "customer@example.com", "CUSTOMER");

        List<OrderedTransactionFake.Write> writes = fixture.tx.writes();
        assertEquals(4, writes.size());
        assertEquals("delete", writes.get(0).operation());
        assertSame(fixture.uidRef, writes.get(0).reference());
        assertEquals("create", writes.get(1).operation());
        assertSame(fixture.newUserRef, writes.get(1).reference());
        assertEquals("create", writes.get(2).operation());
        assertSame(fixture.uidRef, writes.get(2).reference());
        assertEquals("create", writes.get(3).operation());
        assertSame(fixture.emailRef, writes.get(3).reference());
    }

    @Test
    void liveUserWithSameEmailStillConflicts() {
        Fixture fixture = new Fixture();
        when(fixture.lookups.document(anyString())).thenReturn(fixture.uidRef, fixture.emailRef);
        fixture.tx.read(fixture.uidRef, fixture.snapshot(false))
                .read(fixture.emailRef, fixture.snapshot(true, "userId", "live-user"));
        fixture.targetUser("live-user", fixture.snapshot(true));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> new UserAccountRepository(fixture.firebase)
                        .insertFirebaseUser("uid-new", "Person", "person@example.com", "CUSTOMER"));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        assertEquals("Please use another account.", error.getReason());
        assertTrue(fixture.tx.writes().isEmpty());
    }

    @Test
    void liveUserWithSameUidStillConflicts() {
        Fixture fixture = new Fixture();
        when(fixture.lookups.document(anyString())).thenReturn(fixture.uidRef, fixture.emailRef);
        fixture.tx.read(fixture.uidRef, fixture.snapshot(true, "userId", "live-uid-user"))
                .read(fixture.emailRef, fixture.snapshot(false));
        fixture.targetUser("live-uid-user", fixture.snapshot(true));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> new UserAccountRepository(fixture.firebase)
                        .insertFirebaseUser("uid-taken", "Person", "person@example.com", "CUSTOMER"));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        assertEquals("Please use another account.", error.getReason());
        assertTrue(fixture.tx.writes().isEmpty());
    }

    @Test
    void adminPromotionRemovesShopLinkAndRefreshesIdentityLookups() {
        Fixture fixture = new Fixture();
        DocumentReference userRef = mock(DocumentReference.class);
        when(fixture.users.document("user-3")).thenReturn(userRef);
        when(fixture.lookups.document(anyString())).thenReturn(fixture.uidRef, fixture.emailRef);
        fixture.tx.read(userRef, fixture.snapshot(true))
                .read(fixture.adminRef, fixture.snapshot(false))
                .read(fixture.uidRef, fixture.snapshot(true, "userId", "user-3"))
                .read(fixture.emailRef, fixture.snapshot(true, "userId", "user-3"));

        new UserAccountRepository(fixture.firebase).bindAndPromotePlatformAdmin(
                "user-3", "admin-uid", "Administrator", " ADMIN@Example.com ");

        List<OrderedTransactionFake.Write> writes = fixture.tx.writes();
        assertEquals(4, writes.size());
        assertEquals("update", writes.get(0).operation());
        assertSame(userRef, writes.get(0).reference());
        Map<String, Object> user = writes.get(0).data();
        assertEquals("PLATFORM_ADMIN", user.get("role"));
        assertTrue(user.containsKey("shopId") && user.get("shopId") != null);
        assertEquals("admin-uid", user.get("firebaseUid"));
        assertEquals("ADMIN@Example.com", user.get("email"));
        assertEquals("admin@example.com", user.get("normalizedEmail"));
        assertEquals("set", writes.get(1).operation());
        assertSame(fixture.uidRef, writes.get(1).reference());
        assertEquals(Map.of("userId", "user-3"), writes.get(1).data());
        assertEquals("set", writes.get(2).operation());
        assertSame(fixture.emailRef, writes.get(2).reference());
        assertEquals(Map.of("userId", "user-3"), writes.get(2).data());
        assertEquals("create", writes.get(3).operation());
        assertSame(fixture.adminRef, writes.get(3).reference());
        assertEquals(Map.of("userId", "user-3"), writes.get(3).data());
    }

    @Test
    void aSecondPlatformAdminIsRejectedTransactionally() {
        Fixture fixture = new Fixture();
        DocumentReference userRef = mock(DocumentReference.class);
        when(fixture.users.document("new-admin")).thenReturn(userRef);
        fixture.tx.read(userRef, fixture.snapshot(true))
                .read(fixture.adminRef, fixture.snapshot(true, "userId", "existing-admin"));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> new UserAccountRepository(fixture.firebase).promotePlatformAdmin("new-admin"));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        assertEquals("A platform administrator is already configured.", error.getReason());
        assertTrue(fixture.tx.writes().isEmpty());
    }

    @Test
    void deletingIdentityLookupsFreesBothPointersForReuse() {
        Fixture fixture = new Fixture();
        when(fixture.lookups.document(anyString())).thenReturn(fixture.uidRef, fixture.emailRef);
        com.google.cloud.firestore.WriteBatch batch = mock(com.google.cloud.firestore.WriteBatch.class);
        when(fixture.db.batch()).thenReturn(batch);
        org.mockito.Mockito.doReturn(ApiFutures.immediateFuture(List.of())).when(batch).commit();

        new UserAccountRepository(fixture.firebase).deleteIdentityLookups("uid-9", " Freed@Example.com ");

        org.mockito.Mockito.verify(batch).delete(fixture.uidRef);
        org.mockito.Mockito.verify(batch).delete(fixture.emailRef);
        org.mockito.Mockito.verify(batch).commit();
    }

    private static final class Fixture {
        final FirebaseAdminTokenVerifier firebase = mock(FirebaseAdminTokenVerifier.class);
        final Firestore db = mock(Firestore.class);
        final CollectionReference users = mock(CollectionReference.class);
        final CollectionReference lookups = mock(CollectionReference.class);
        final CollectionReference metadata = mock(CollectionReference.class);
        final DocumentReference newUserRef = mock(DocumentReference.class);
        final DocumentReference uidRef = mock(DocumentReference.class);
        final DocumentReference emailRef = mock(DocumentReference.class);
        final DocumentReference adminRef = mock(DocumentReference.class);
        final OrderedTransactionFake tx = new OrderedTransactionFake();

        @SuppressWarnings("unchecked")
        Fixture() {
            when(firebase.firestore()).thenReturn(db);
            when(db.collection("users")).thenReturn(users);
            when(db.collection("userIdentityLookups")).thenReturn(lookups);
            when(db.collection("systemMetadata")).thenReturn(metadata);
            when(metadata.document("platformAdmin")).thenReturn(adminRef);
            when(users.document()).thenReturn(newUserRef);
            when(newUserRef.getId()).thenReturn("auto-user-id");
            when(db.runTransaction(any(Transaction.Function.class))).thenAnswer(invocation -> {
                Transaction.Function<Object> work = invocation.getArgument(0);
                try {
                    return ApiFutures.immediateFuture(work.updateCallback(tx.transaction()));
                } catch (Exception exception) {
                    return ApiFutures.immediateFailedFuture(exception);
                }
            });
        }

        DocumentSnapshot snapshot(boolean exists, String... keyValues) {
            DocumentSnapshot snapshot = mock(DocumentSnapshot.class);
            when(snapshot.exists()).thenReturn(exists);
            for (int index = 0; index + 1 < keyValues.length; index += 2) {
                when(snapshot.getString(keyValues[index])).thenReturn(keyValues[index + 1]);
            }
            return snapshot;
        }

        /** Stubs the target-user reference; a null snapshot leaves the read unregistered (missing). */
        void targetUser(String userId, DocumentSnapshot snapshot) {
            DocumentReference reference = mock(DocumentReference.class);
            when(users.document(userId)).thenReturn(reference);
            if (snapshot != null) tx.read(reference, snapshot);
        }
    }
}
