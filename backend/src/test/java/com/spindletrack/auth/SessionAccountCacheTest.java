package com.spindletrack.auth;

import com.spindletrack.security.FirebaseTokenVerifier;
import com.spindletrack.security.FirebaseBearerAuthenticationFilter;
import com.spindletrack.security.FirebaseAdminTokenVerifier;
import com.spindletrack.security.FirebaseIdentity;

import com.spindletrack.common.model.UserAccount;
import com.spindletrack.common.repository.UserAccountRepository;
import com.spindletrack.common.service.SessionAccountCache;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;

import com.google.api.core.ApiFutures;
import com.google.cloud.firestore.CollectionReference;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

class SessionAccountCacheTest {
    @AfterEach
    void clearSecurityContext() { SecurityContextHolder.clearContext(); }

    @Test
    void repeatedAuthLookupsReadFirestoreOnce() {
        Fixture f = new Fixture();
        DocumentSnapshot user = f.activeUser();
        DocumentSnapshot shop = f.shop("ACTIVE");
        f.stubPointer();
        when(f.userRef.get()).thenReturn(ApiFutures.immediateFuture(user));
        when(f.shopRef.get()).thenReturn(ApiFutures.immediateFuture(shop));

        UserAccount first = f.repository.findByFirebaseUid("uid-1").orElseThrow();
        UserAccount second = f.repository.findByFirebaseUid("uid-1").orElseThrow();

        assertEquals("STAFF", first.role());
        assertEquals(first, second);
        verify(f.pointerRef, times(1)).get();
        verify(f.userRef, times(1)).get();
        verify(f.shopRef, times(1)).get();
    }

    @Test
    void disabledUserIsSeenImmediatelyAfterInvalidation() {
        Fixture f = new Fixture();
        DocumentSnapshot active = f.user("STAFF", true);
        DocumentSnapshot disabled = f.user("STAFF", false);
        DocumentSnapshot shop = f.shop("ACTIVE");
        f.stubPointer();
        when(f.userRef.get()).thenReturn(
                ApiFutures.immediateFuture(active),
                ApiFutures.immediateFuture(disabled));
        when(f.shopRef.get()).thenReturn(ApiFutures.immediateFuture(shop));

        assertTrue(f.repository.findByFirebaseUid("uid-1").orElseThrow().active());
        f.cache.invalidate("uid-1");
        assertFalse(f.repository.findByFirebaseUid("uid-1").orElseThrow().active());
    }

    @Test
    void rejectedShopStatusIsSeenImmediatelyAfterInvalidation() {
        Fixture f = new Fixture();
        DocumentSnapshot user = f.activeUser();
        DocumentSnapshot active = f.shop("ACTIVE");
        DocumentSnapshot rejected = f.shop("REJECTED");
        f.stubPointer();
        when(f.userRef.get()).thenReturn(ApiFutures.immediateFuture(user));
        when(f.shopRef.get()).thenReturn(
                ApiFutures.immediateFuture(active),
                ApiFutures.immediateFuture(rejected));

        assertEquals("ACTIVE", f.repository.findByFirebaseUid("uid-1").orElseThrow().shopStatus());
        f.cache.invalidateAll();
        assertEquals("REJECTED", f.repository.findByFirebaseUid("uid-1").orElseThrow().shopStatus());
    }

    @Test
    void filterBlocksDisabledUserAfterInvalidation() throws Exception {
        Fixture f = new Fixture();
        DocumentSnapshot active = f.user("STAFF", true);
        DocumentSnapshot disabled = f.user("STAFF", false);
        DocumentSnapshot shop = f.shop("ACTIVE");
        f.stubPointer();
        when(f.userRef.get()).thenReturn(
                ApiFutures.immediateFuture(active),
                ApiFutures.immediateFuture(disabled));
        when(f.shopRef.get()).thenReturn(ApiFutures.immediateFuture(shop));

        f.repository.findByFirebaseUid("uid-1");
        f.cache.invalidateAll();

        MockHttpServletResponse response = f.runFilter("GET", "/api/shops/services");
        assertEquals(403, response.getStatus());
        assertTrue(response.getContentAsString().contains("This account is inactive."));
    }

    @Test
    void filterBlocksShopOperationsWhenShopBecomesRejectedAfterInvalidation() throws Exception {
        Fixture f = new Fixture();
        DocumentSnapshot user = f.activeUser();
        DocumentSnapshot active = f.shop("ACTIVE");
        DocumentSnapshot rejected = f.shop("REJECTED");
        f.stubPointer();
        when(f.userRef.get()).thenReturn(ApiFutures.immediateFuture(user));
        when(f.shopRef.get()).thenReturn(
                ApiFutures.immediateFuture(active),
                ApiFutures.immediateFuture(rejected));

        f.repository.findByFirebaseUid("uid-1");
        f.cache.invalidateAll();

        MockHttpServletResponse response = f.runFilter("GET", "/api/shops/services");
        assertEquals(403, response.getStatus());
        assertTrue(response.getContentAsString().contains("SHOP_NOT_ACTIVE"));
    }

    private static final class Fixture {
        final FirebaseAdminTokenVerifier firebase = mock(FirebaseAdminTokenVerifier.class);
        final Firestore db = mock(Firestore.class);
        final CollectionReference lookups = mock(CollectionReference.class);
        final CollectionReference users = mock(CollectionReference.class);
        final CollectionReference shops = mock(CollectionReference.class);
        final DocumentReference pointerRef = mock(DocumentReference.class);
        final DocumentReference userRef = mock(DocumentReference.class);
        final DocumentReference shopRef = mock(DocumentReference.class);
        final SessionAccountCache cache = new SessionAccountCache();
        final UserAccountRepository repository;

        Fixture() {
            when(firebase.firestore()).thenReturn(db);
            when(db.collection("userIdentityLookups")).thenReturn(lookups);
            when(db.collection("users")).thenReturn(users);
            when(db.collection("shops")).thenReturn(shops);
            when(lookups.document(anyString())).thenReturn(pointerRef);
            when(users.document("user-1")).thenReturn(userRef);
            when(shops.document("shop-1")).thenReturn(shopRef);
            repository = new UserAccountRepository(firebase, cache);
        }

        void stubPointer() {
            DocumentSnapshot pointer = mock(DocumentSnapshot.class);
            when(pointer.exists()).thenReturn(true);
            when(pointer.getString("userId")).thenReturn("user-1");
            when(pointerRef.get()).thenReturn(ApiFutures.immediateFuture(pointer));
        }

        DocumentSnapshot activeUser() { return user("STAFF", true); }

        DocumentSnapshot user(String role, boolean active) {
            DocumentSnapshot user = mock(DocumentSnapshot.class);
            when(user.exists()).thenReturn(true);
            when(user.getId()).thenReturn("user-1");
            when(user.getString("firebaseUid")).thenReturn("uid-1");
            when(user.getString("displayName")).thenReturn("Alex");
            when(user.getString("email")).thenReturn("alex@example.com");
            when(user.getString("role")).thenReturn(role);
            when(user.getBoolean("active")).thenReturn(active);
            when(user.getString("shopId")).thenReturn("shop-1");
            when(user.getString("pendingShopId")).thenReturn(null);
            return user;
        }

        DocumentSnapshot shop(String status) {
            DocumentSnapshot shop = mock(DocumentSnapshot.class);
            when(shop.exists()).thenReturn(true);
            when(shop.getString("status")).thenReturn(status);
            return shop;
        }

        MockHttpServletResponse runFilter(String method, String path) throws Exception {
            FirebaseTokenVerifier verifier = mock(FirebaseTokenVerifier.class);
            when(verifier.verify("signed-token"))
                    .thenReturn(new FirebaseIdentity("uid-1", "alex@example.com", "Alex"));
            FirebaseBearerAuthenticationFilter filter = new FirebaseBearerAuthenticationFilter(
                    verifier, repository, new ObjectMapper(), "admin@example.com");
            MockHttpServletRequest request = new MockHttpServletRequest(method, path);
            request.addHeader("Authorization", "Bearer signed-token");
            MockHttpServletResponse response = new MockHttpServletResponse();
            filter.doFilterInternal(request, response, (servletRequest, servletResponse) ->
                    fail("The request must be rejected before reaching the controller."));
            return response;
        }
    }
}
