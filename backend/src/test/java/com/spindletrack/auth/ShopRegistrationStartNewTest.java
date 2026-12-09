package com.spindletrack.auth;

import com.spindletrack.welcome.service.RegistrationNotificationService;
import com.spindletrack.welcome.service.ShopRegistrationService;
import com.spindletrack.welcome.service.ShopRegistrationEligibility;

import com.spindletrack.security.FirebaseAdminTokenVerifier;

import com.spindletrack.common.model.UserAccount;
import com.spindletrack.common.util.ShopDocumentPolicy;
import com.spindletrack.common.util.ShopDocumentAccessPolicy;
import com.spindletrack.common.repository.ShopDocumentRepository;
import com.spindletrack.common.repository.UserAccountRepository;
import com.spindletrack.common.service.FileStorageService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import com.google.api.core.ApiFutures;
import com.google.cloud.firestore.CollectionReference;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Transaction;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class ShopRegistrationStartNewTest {

    @Test
    void rejectedApplicantArchivesOldApplicationAndClearsPendingLink() throws Exception {
        Stage stage = new Stage("REJECTED");

        stage.service().startNewApplication("firebase-c");

        verify(stage.tx).update(eq(stage.shopRef), argThat(data -> data.containsKey("archivedAt")));
        verify(stage.tx).update(eq(stage.userRef),
                argThat(data -> data.containsKey("pendingShopId") && data.get("pendingShopId") != null));
        verify(stage.tx).create(eq(stage.historyRef), argThat(data -> "REAPPLIED".equals(data.get("action"))));
    }

    @Test
    void pendingApplicationCannotStartANewOne() throws Exception {
        Stage stage = new Stage("PENDING");

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> stage.service().startNewApplication("firebase-c"));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        verify(stage.tx, never()).update(any(DocumentReference.class), any(java.util.Map.class));
    }

    private static final class Stage {
        final FirebaseAdminTokenVerifier firebase = mock(FirebaseAdminTokenVerifier.class);
        final UserAccountRepository users = mock(UserAccountRepository.class);
        final Firestore db = mock(Firestore.class);
        final DocumentReference userRef = mock(DocumentReference.class);
        final DocumentReference shopRef = mock(DocumentReference.class);
        final DocumentReference historyRef = mock(DocumentReference.class);
        final Transaction tx = mock(Transaction.class);

        Stage(String shopStatus) throws Exception {
            CollectionReference usersCollection = mock(CollectionReference.class);
            CollectionReference shopsCollection = mock(CollectionReference.class);
            CollectionReference historyCollection = mock(CollectionReference.class);
            when(firebase.firestore()).thenReturn(db);
            when(db.collection("users")).thenReturn(usersCollection);
            when(db.collection("shops")).thenReturn(shopsCollection);
            when(db.collection("shopReviewHistory")).thenReturn(historyCollection);
            when(usersCollection.document("user-1")).thenReturn(userRef);
            when(shopsCollection.document("shop-1")).thenReturn(shopRef);
            when(historyCollection.document()).thenReturn(historyRef);

            when(users.findByFirebaseUid("firebase-c")).thenReturn(Optional.of(new UserAccount(
                    "user-1", "firebase-c", "Applicant", "c@example.test", "CUSTOMER", true,
                    null, shopStatus, null, null, null, "shop-1")));

            DocumentSnapshot user = mock(DocumentSnapshot.class);
            when(user.exists()).thenReturn(true);
            when(user.getString("firebaseUid")).thenReturn("firebase-c");
            when(user.getString("pendingShopId")).thenReturn("shop-1");
            DocumentSnapshot shop = mock(DocumentSnapshot.class);
            when(shop.exists()).thenReturn(true);
            when(shop.getString("status")).thenReturn(shopStatus);
            when(tx.get(userRef)).thenReturn(ApiFutures.immediateFuture(user));
            when(tx.get(shopRef)).thenReturn(ApiFutures.immediateFuture(shop));

            when(db.runTransaction(any(Transaction.Function.class))).thenAnswer(invocation -> {
                Transaction.Function<Object> work = invocation.getArgument(0);
                try {
                    return ApiFutures.immediateFuture(work.updateCallback(tx));
                } catch (Exception exception) {
                    return ApiFutures.immediateFailedFuture(exception);
                }
            });
        }

        ShopRegistrationService service() {
            return new ShopRegistrationService(firebase, users, new ShopRegistrationEligibility(),
                    mock(ShopDocumentRepository.class), mock(ShopDocumentPolicy.class),
                    mock(FileStorageService.class), mock(ShopDocumentAccessPolicy.class),
                    mock(RegistrationNotificationService.class));
        }
    }
}
