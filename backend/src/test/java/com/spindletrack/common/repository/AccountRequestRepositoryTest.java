package com.spindletrack.common.repository;

import com.spindletrack.common.model.UserAccount;
import com.spindletrack.common.repository.AccountRequestRepository.AccountRequestRecord;
import com.spindletrack.common.util.OrderedTransactionFake;
import com.spindletrack.security.FirebaseAdminTokenVerifier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.google.api.core.ApiFutures;
import com.google.cloud.firestore.CollectionReference;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Query;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import com.google.cloud.firestore.QuerySnapshot;
import com.google.cloud.firestore.Transaction;
import com.google.cloud.firestore.WriteBatch;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class AccountRequestRepositoryTest {
    @Test
    void submitCreatesAPendingRequestKeyedByTheUser() {
        Fixture fixture = new Fixture();
        DocumentReference requestRef = fixture.doc("accountRequests", "user-1");
        fixture.tx.read(requestRef, fixture.snapshot(false));

        AccountRequestRecord record = fixture.repository().submit(customer(), "DELETE", " Please remove me ");

        assertEquals("PENDING", record.status());
        assertEquals("DELETE", record.type());
        assertEquals("Please remove me", record.reason());
        assertEquals(1, fixture.tx.writes().size());
        OrderedTransactionFake.Write write = fixture.tx.writes().get(0);
        assertEquals("set", write.operation());
        assertSame(requestRef, write.reference());
        assertEquals("PENDING", write.data().get("status"));
        assertEquals("uid-1", write.data().get("firebaseUid"));
        assertEquals("deleted@example.com", write.data().get("email"));
    }

    @Test
    void submitRejectsASecondOpenRequest() {
        Fixture fixture = new Fixture();
        DocumentReference requestRef = fixture.doc("accountRequests", "user-1");
        fixture.tx.read(requestRef, fixture.snapshot(true, "status", "PENDING"));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> fixture.repository().submit(customer(), "DEACTIVATE", null));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        assertTrue(fixture.tx.writes().isEmpty());
    }

    @Test
    void deactivationUpdatesTheUserAndWritesAnAuditEntry() {
        Fixture fixture = new Fixture();
        DocumentReference requestRef = fixture.doc("accountRequests", "user-1");
        DocumentReference userRef = fixture.doc("users", "user-1");
        DocumentReference auditRef = fixture.newAuditRef();
        fixture.tx.read(requestRef, fixture.snapshot(true, "status", "PENDING", "type", "DEACTIVATE",
                        "email", "deleted@example.com", "role", "CUSTOMER"))
                .read(userRef, fixture.snapshot(true));

        fixture.repository().decideDeactivation("user-1", "admin-user");

        List<OrderedTransactionFake.Write> writes = fixture.tx.writes();
        assertEquals(3, writes.size());
        assertEquals("update", writes.get(0).operation());
        assertSame(userRef, writes.get(0).reference());
        assertEquals(false, writes.get(0).data().get("active"));
        assertEquals("DEACTIVATED", writes.get(0).data().get("status"));
        assertEquals("update", writes.get(1).operation());
        assertSame(requestRef, writes.get(1).reference());
        assertEquals("APPROVED", writes.get(1).data().get("status"));
        assertEquals("admin-user", writes.get(1).data().get("decidedBy"));
        assertEquals("create", writes.get(2).operation());
        assertSame(auditRef, writes.get(2).reference());
        assertEquals("ACCOUNT_DEACTIVATED", writes.get(2).data().get("action"));
    }

    @Test
    void rejectionNeedsAPendingRequestAndStoresTheReason() {
        Fixture fixture = new Fixture();
        DocumentReference requestRef = fixture.doc("accountRequests", "user-1");
        fixture.newAuditRef();
        fixture.tx.read(requestRef, fixture.snapshot(true, "status", "PENDING", "type", "DELETE",
                "email", "deleted@example.com", "role", "CUSTOMER"));

        fixture.repository().decideReject("user-1", "admin-user", "Active orders");

        List<OrderedTransactionFake.Write> writes = fixture.tx.writes();
        assertEquals(2, writes.size());
        assertEquals("REJECTED", writes.get(0).data().get("status"));
        assertEquals("Active orders", writes.get(0).data().get("decisionReason"));
        assertEquals("ACCOUNT_REQUEST_REJECTED", writes.get(1).data().get("action"));
    }

    @Test
    void alreadyDecidedRequestCannotBeDecidedAgain() {
        Fixture fixture = new Fixture();
        DocumentReference requestRef = fixture.doc("accountRequests", "user-1");
        fixture.tx.read(requestRef, fixture.snapshot(true, "status", "APPROVED"));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> fixture.repository().decideReject("user-1", "admin-user", null));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        assertTrue(fixture.tx.writes().isEmpty());
    }

    @Test
    void staffReleaseMovesTheAccountBackToCustomerBeforeDeletion() {
        Fixture fixture = new Fixture();
        DocumentReference userRef = fixture.doc("users", "user-1");
        fixture.tx.read(userRef, fixture.snapshot(true, "role", "STAFF", "firebaseUid", "uid-1"));

        String uid = fixture.repository().releaseStaff("user-1");

        assertEquals("uid-1", uid);
        OrderedTransactionFake.Write write = fixture.tx.writes().get(0);
        assertEquals("update", write.operation());
        assertEquals("CUSTOMER", write.data().get("role"));
        assertTrue(write.data().containsKey("shopId"));
    }

    @Test
    void deletionCompletionDeletesTheAdminMarkerOnlyWhenItPointedAtTheUser() {
        Fixture fixture = new Fixture();
        DocumentReference requestRef = fixture.doc("accountRequests", "user-1");
        DocumentReference markerRef = fixture.doc("systemMetadata", "platformAdmin");
        fixture.newAuditRef();
        fixture.tx.read(requestRef, fixture.snapshot(true, "status", "PENDING", "type", "DELETE",
                        "email", "deleted@example.com", "role", "CUSTOMER"))
                .read(markerRef, fixture.snapshot(true, "userId", "user-1"));

        fixture.repository().markDeletionComplete("user-1", "admin-user", "Skipped cleanup for: profile picture.");

        List<OrderedTransactionFake.Write> writes = fixture.tx.writes();
        assertEquals(3, writes.size());
        assertEquals("APPROVED", writes.get(0).data().get("status"));
        assertEquals("Skipped cleanup for: profile picture.", writes.get(0).data().get("lastError"));
        assertEquals("create", writes.get(1).operation());
        assertEquals("delete", writes.get(2).operation());
        assertSame(markerRef, writes.get(2).reference());
    }

    @Test
    void purgeDeletesUserNotificationsAndInvitations() {
        Fixture fixture = new Fixture();
        QueryDocumentSnapshot notification = fixture.queryDocument();
        QueryDocumentSnapshot invitation = fixture.queryDocument();
        fixture.stubQuery("notifications", "firebaseUid", "uid-1", List.of(notification));
        fixture.stubQuery("staffInvitations", "normalizedEmail", "deleted@example.com", List.of(invitation));
        DocumentReference markerRef = fixture.doc("systemMetadata", "platformAdmin");
        DocumentSnapshot missingMarker = fixture.snapshot(false);
        when(markerRef.get()).thenReturn(ApiFutures.immediateFuture(missingMarker));
        DocumentReference userRef = fixture.doc("users", "user-1");
        WriteBatch batch = mock(WriteBatch.class);
        when(fixture.db.batch()).thenReturn(batch);
        doReturn(ApiFutures.immediateFuture(List.of())).when(batch).commit();

        fixture.repository().purgeAccountRecords("user-1", "uid-1", "deleted@example.com");

        verify(batch).delete(notification.getReference());
        verify(batch).delete(invitation.getReference());
        verify(batch).delete(userRef);
    }

    @Test
    void lastActiveAdministratorIsDetectedFromTheUsersCollection() {
        Fixture fixture = new Fixture();
        Query admins = mock(Query.class);
        when(fixture.collection("users").whereEqualTo("role", "PLATFORM_ADMIN")).thenReturn(admins);
        QuerySnapshot rows = mock(QuerySnapshot.class);
        when(rows.getDocuments()).thenReturn(List.of());
        when(admins.get()).thenReturn(ApiFutures.immediateFuture(rows));

        assertTrue(fixture.repository().isLastActiveAdmin("PLATFORM_ADMIN"));
        assertEquals(false, fixture.repository().isLastActiveAdmin("CUSTOMER"));
    }

    private static UserAccount customer() {
        return new UserAccount("user-1", "uid-1", "Deleted User", "deleted@example.com", "CUSTOMER", true,
                null, null);
    }

    private static final class Fixture {
        final FirebaseAdminTokenVerifier firebase = mock(FirebaseAdminTokenVerifier.class);
        final Firestore db = mock(Firestore.class);
        final OrderedTransactionFake tx = new OrderedTransactionFake();
        final Map<String, CollectionReference> collections = new HashMap<>();
        final Map<String, DocumentReference> documents = new HashMap<>();

        Fixture() {
            when(firebase.firestore()).thenReturn(db);
            when(db.runTransaction(any(Transaction.Function.class))).thenAnswer(invocation -> {
                Transaction.Function<Object> work = invocation.getArgument(0);
                try {
                    return ApiFutures.immediateFuture(work.updateCallback(tx.transaction()));
                } catch (Exception exception) {
                    return ApiFutures.immediateFailedFuture(exception);
                }
            });
        }

        AccountRequestRepository repository() {
            return new AccountRequestRepository(firebase);
        }

        CollectionReference collection(String name) {
            return collections.computeIfAbsent(name, key -> {
                CollectionReference reference = mock(CollectionReference.class);
                when(db.collection(key)).thenReturn(reference);
                return reference;
            });
        }

        DocumentReference doc(String collectionName, String id) {
            String key = collectionName + "/" + id;
            return documents.computeIfAbsent(key, ignored -> {
                DocumentReference reference = mock(DocumentReference.class);
                when(collection(collectionName).document(id)).thenReturn(reference);
                return reference;
            });
        }

        DocumentReference ref(String collectionName, String id) {
            return doc(collectionName, id);
        }

        DocumentReference newAuditRef() {
            DocumentReference reference = mock(DocumentReference.class);
            when(collection("accountAudit").document()).thenReturn(reference);
            return reference;
        }

        DocumentSnapshot snapshot(boolean exists, String... keyValues) {
            return documentSnapshot(exists, (Object[]) keyValues);
        }

        DocumentSnapshot documentSnapshot(boolean exists, Object... keyValues) {
            DocumentSnapshot snapshot = mock(DocumentSnapshot.class);
            when(snapshot.exists()).thenReturn(exists);
            for (int index = 0; index + 1 < keyValues.length; index += 2) {
                Object value = keyValues[index + 1];
                if (value instanceof Boolean bool) {
                    when(snapshot.getBoolean((String) keyValues[index])).thenReturn(bool);
                } else {
                    when(snapshot.getString((String) keyValues[index])).thenReturn((String) value);
                }
            }
            return snapshot;
        }

        QueryDocumentSnapshot queryDocument() {
            QueryDocumentSnapshot snapshot = mock(QueryDocumentSnapshot.class);
            when(snapshot.getReference()).thenReturn(mock(DocumentReference.class));
            return snapshot;
        }

        void stubQuery(String collectionName, String field, String value, List<QueryDocumentSnapshot> documents) {
            Query query = mock(Query.class);
            when(collection(collectionName).whereEqualTo(field, value)).thenReturn(query);
            QuerySnapshot snapshot = mock(QuerySnapshot.class);
            when(snapshot.getDocuments()).thenReturn(documents);
            when(query.get()).thenReturn(ApiFutures.immediateFuture(snapshot));
        }
    }
}
