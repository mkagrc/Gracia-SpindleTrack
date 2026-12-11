package com.spindletrack.common.service;

import com.spindletrack.common.repository.UserAccountRepository;
import com.spindletrack.common.util.OrderedTransactionFake;
import com.spindletrack.payment.paypal.PayPalGateway;
import com.spindletrack.security.FirebaseAdminTokenVerifier;
import com.spindletrack.security.FirebasePrincipal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Optional;

import com.google.api.core.ApiFutures;
import com.google.cloud.firestore.CollectionReference;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Transaction;
import com.spindletrack.common.model.UserAccount;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class CheckoutDraftServiceTest {

    @Test
    void confirmComputesTheAmountServerSideAndCreatesOnlyADraft() throws Exception {
        Fixture f = new Fixture();
        f.runTransaction();
        ShopOrderService.CreateOrderRequest request = f.onlineRequest("00000000-0000-4000-8000-000000000201");

        ShopOrderService.CheckoutDraft draft = new ShopOrderService(f.firebase, null, f.users)
                .createCheckoutDraft(f.staff(), request);

        assertEquals("draft-1", draft.id());
        assertEquals("AWAITING_PAYMENT", draft.status());
        assertEquals(new BigDecimal("35.25"), draft.serviceSubtotal());
        assertEquals(new BigDecimal("35.25"), draft.totalPrice());
        assertEquals("kg", draft.quantityUnit());
        assertEquals("customer@example.com", draft.customerEmail());

        OrderedTransactionFake.Write created = f.write("create", f.draftRef);
        assertEquals("AWAITING_PAYMENT", created.data().get("status"));
        assertEquals(3525L, created.data().get("totalPriceCentavos"));
        assertEquals("staff-uid", created.data().get("createdByUid"));
        assertEquals("customer-1", created.data().get("customerUserId"));
        assertEquals("auth-uid-1", created.data().get("customerUid"));
        assertEquals("ONLINE", created.data().get("paymentMethodPreference"));
        assertEquals("PAY_NOW", created.data().get("paymentTiming"));
        f.write("create", f.requestRef);
        f.write("set", f.lockRef);
        assertTrue(f.tx.writes().stream().noneMatch(write -> write.reference() == f.orderRef),
                "Confirming a checkout must not create a real order");
    }

    @Test
    void repeatedClientRequestReturnsTheOriginalDraftWithoutCreatingAnother() throws Exception {
        Fixture f = new Fixture();
        f.runTransaction();
        ShopOrderService service = new ShopOrderService(f.firebase, null, f.users);
        ShopOrderService.CreateOrderRequest request = f.onlineRequest("00000000-0000-4000-8000-000000000202");
        service.createCheckoutDraft(f.staff(), request);

        Object fingerprint = f.write("create", f.draftRef).data().get("requestFingerprint");
        f.stubActiveDraft("AWAITING_PAYMENT", (String) fingerprint);
        f.resetTransaction();
        when(f.requestSnapshot.exists()).thenReturn(true);
        when(f.requestSnapshot.getString("requestFingerprint")).thenReturn((String) fingerprint);
        when(f.requestSnapshot.getString("draftId")).thenReturn("draft-1");
        f.tx.read(f.shopRef, f.shopSnapshot).read(f.requestRef, f.requestSnapshot).read(f.draftRef, f.draftSnapshot);

        ShopOrderService.CheckoutDraft replay = service.createCheckoutDraft(f.staff(), request);

        assertEquals("draft-1", replay.id());
        assertTrue(f.tx.writes().isEmpty(), "A duplicate confirm must not write another draft");
    }

    @Test
    void aSecondCheckoutForTheSameCustomerIsRejectedWhileTheFirstIsActive() throws Exception {
        Fixture f = new Fixture();
        f.stubActiveDraft("AWAITING_PAYMENT", "00000000-0000-4000-8000-000000000203");
        f.stubLock("draft-1", "customer-1");
        f.runTransaction();

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> new ShopOrderService(f.firebase, null, f.users)
                        .createCheckoutDraft(f.staff(), f.onlineRequest("00000000-0000-4000-8000-000000000204")));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        assertTrue(f.tx.writes().isEmpty());
    }

    @Test
    void anotherCustomerCannotReadOrPayTheDraft() throws Exception {
        Fixture f = new Fixture();
        f.stubActiveDraft("AWAITING_PAYMENT", "fingerprint");
        when(f.draftSnapshot.getString("customerUserId")).thenReturn("customer-2");
        when(f.draftRef.get()).thenReturn(ApiFutures.immediateFuture(f.draftSnapshot));

        ShopOrderService service = new ShopOrderService(f.firebase, f.paypal);
        ResponseStatusException read = assertThrows(ResponseStatusException.class,
                () -> service.declineMyCheckoutDraft(f.customer(), "draft-1"));
        assertEquals(HttpStatus.NOT_FOUND, read.getStatusCode());

        ResponseStatusException readById = assertThrows(ResponseStatusException.class,
                () -> service.getMyCheckoutDraft(f.customer(), "draft-1"));
        assertEquals(HttpStatus.NOT_FOUND, readById.getStatusCode());

        ResponseStatusException pay = assertThrows(ResponseStatusException.class,
                () -> service.createMyCheckoutDraftPayPalOrder(f.customer(), "draft-1", null));
        assertEquals(HttpStatus.NOT_FOUND, pay.getStatusCode());
        verify(f.paypal, never()).createOrder(any(), any(), any());
    }

    @Test
    void onlyTheStaffMemberWhoConfirmedCanCreateTheOrder() throws Exception {
        Fixture f = new Fixture();
        f.stubActiveDraft("PAID", "fingerprint");
        when(f.draftSnapshot.getString("createdByUid")).thenReturn("another-staff-uid");
        when(f.draftRef.get()).thenReturn(ApiFutures.immediateFuture(f.draftSnapshot));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> new ShopOrderService(f.firebase).createOrderFromCheckoutDraft(f.staff(), "draft-1"));

        assertEquals(HttpStatus.FORBIDDEN, error.getStatusCode());
    }

    @Test
    void staffCannotCreateTheOrderBeforePaymentIsReceived() throws Exception {
        Fixture f = new Fixture();
        f.stubActiveDraft("AWAITING_PAYMENT", "fingerprint");
        when(f.draftSnapshot.getString("createdByUid")).thenReturn("staff-uid");
        when(f.draftRef.get()).thenReturn(ApiFutures.immediateFuture(f.draftSnapshot));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> new ShopOrderService(f.firebase).createOrderFromCheckoutDraft(f.staff(), "draft-1"));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
    }

    @Test
    void staffCanCancelAnUnpaidDraftButNotAPaidOne() throws Exception {
        Fixture f = new Fixture();
        f.stubActiveDraft("AWAITING_PAYMENT", "fingerprint");
        f.stubLock("draft-1", "customer-1");
        f.runTransaction();

        ShopOrderService.CheckoutDraft cancelled = new ShopOrderService(f.firebase)
                .cancelCheckoutDraft(f.staff(), "draft-1");

        assertEquals("CANCELLED", cancelled.status());
        assertEquals("CANCELLED", f.write("update", f.draftRef).data().get("status"));
        assertTrue(f.tx.writes().stream().anyMatch(write -> "delete".equals(write.operation())
                && write.reference() == f.lockRef));

        Fixture paid = new Fixture();
        paid.stubActiveDraft("PAID", "fingerprint");
        paid.stubLock("draft-1", "customer-1");
        paid.runTransaction();
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> new ShopOrderService(paid.firebase).cancelCheckoutDraft(paid.staff(), "draft-1"));
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        assertTrue(paid.tx.writes().isEmpty());
    }

    @Test
    void customerDeclineCancelsTheCheckoutAndClearsTheLock() throws Exception {
        Fixture f = new Fixture();
        f.stubActiveDraft("PAYMENT_PENDING", "fingerprint");
        f.stubLock("draft-1", "customer-1");
        f.runTransaction();

        ShopOrderService.CheckoutDraft declined = new ShopOrderService(f.firebase)
                .declineMyCheckoutDraft(f.customer(), "draft-1");

        assertEquals("CANCELLED", declined.status());
        assertEquals("CUSTOMER_DECLINED", f.write("update", f.draftRef).data().get("cancelReason"));
        assertTrue(f.tx.writes().stream().anyMatch(write -> "delete".equals(write.operation())
                && write.reference() == f.lockRef));
    }

    @Test
    void anUnpaidDraftExpiresLazilyAndClearsTheLock() throws Exception {
        Fixture f = new Fixture();
        f.stubActiveDraft("AWAITING_PAYMENT", "fingerprint");
        when(f.draftSnapshot.get("expiresAt")).thenReturn(Date.from(Instant.now().minusSeconds(60)));
        f.stubLock("draft-1", "customer-1");
        when(f.draftRef.get()).thenReturn(ApiFutures.immediateFuture(f.draftSnapshot));
        f.resetTransaction();
        f.tx.read(f.draftRef, f.draftSnapshot).read(f.lockRef, f.lockSnapshot);

        ShopOrderService.CheckoutDraft expired = new ShopOrderService(f.firebase)
                .getCheckoutDraft(f.staff(), "draft-1");

        assertEquals("EXPIRED", expired.status());
        assertEquals("EXPIRED", f.write("update", f.draftRef).data().get("status"));
        assertTrue(f.tx.writes().stream().anyMatch(write -> "delete".equals(write.operation())
                && write.reference() == f.lockRef));
    }

    @Test
    void activeDraftLookupReturnsNullForAnotherCustomerAndClearsTheStaleLock() throws Exception {
        Fixture f = new Fixture();
        f.stubActiveDraft("AWAITING_PAYMENT", "fingerprint");
        when(f.draftSnapshot.getString("customerUserId")).thenReturn("customer-2");
        when(f.draftRef.get()).thenReturn(ApiFutures.immediateFuture(f.draftSnapshot));
        f.stubLock("draft-1", "customer-1");
        when(f.lockRef.get()).thenReturn(ApiFutures.immediateFuture(f.lockSnapshot));
        f.runTransaction();
        f.tx.read(f.lockRef, f.lockSnapshot);

        assertNull(new ShopOrderService(f.firebase).getMyActiveCheckoutDraft(f.customer()));
        assertTrue(f.tx.writes().stream().anyMatch(write -> "delete".equals(write.operation())
                && write.reference() == f.lockRef));
    }

    @Test
    void customerPayPalOrderMarksTheDraftPendingAndReusesTheStoredApprovalUrl() throws Exception {
        Fixture f = new Fixture();
        f.stubActiveDraft("AWAITING_PAYMENT", "fingerprint");
        when(f.draftRef.get()).thenReturn(ApiFutures.immediateFuture(f.draftSnapshot));
        when(f.paypal.createOrder(any(), eq("draft-1"), any())).thenReturn(new PayPalGateway.CreatedOrder(
                "PP-DRAFT-1", "https://sandbox.paypal.example/approve", new BigDecimal("35.25"), "PHP"));
        f.runTransaction();
        f.tx.read(f.draftRef, f.draftSnapshot);

        ShopOrderService.CheckoutDraftPayPalResult result = new ShopOrderService(f.firebase, f.paypal)
                .createMyCheckoutDraftPayPalOrder(f.customer(), "draft-1", null);

        assertEquals("PP-DRAFT-1", result.paypalOrderId());
        assertEquals("https://sandbox.paypal.example/approve", result.approvalUrl());
        assertEquals("PP-DRAFT-1", result.paymentLinkId());
        OrderedTransactionFake.Write pending = f.write("update", f.draftRef);
        assertEquals("PAYMENT_PENDING", pending.data().get("status"));
        assertEquals("PP-DRAFT-1", pending.data().get("paypalOrderId"));
        assertEquals(3525L, pending.data().get("paymentAmountCentavos"));
    }

    @Test
    void customerPayPalOrderRejectsAnAmountThatDoesNotMatchTheDraft() throws Exception {
        Fixture f = new Fixture();
        f.stubActiveDraft("AWAITING_PAYMENT", "fingerprint");
        when(f.draftRef.get()).thenReturn(ApiFutures.immediateFuture(f.draftSnapshot));
        when(f.paypal.createOrder(any(), eq("draft-1"), any())).thenReturn(new PayPalGateway.CreatedOrder(
                "PP-DRAFT-1", "https://sandbox.paypal.example/approve", new BigDecimal("30.00"), "PHP"));
        f.runTransaction();

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> new ShopOrderService(f.firebase, f.paypal)
                        .createMyCheckoutDraftPayPalOrder(f.customer(), "draft-1", null));

        assertEquals(HttpStatus.BAD_GATEWAY, error.getStatusCode());
        assertTrue(f.tx.writes().isEmpty());
    }

    @Test
    void captureVerifiesTheAmountAndMarksTheDraftPaid() throws Exception {
        Fixture f = new Fixture();
        f.stubActiveDraft("PAYMENT_PENDING", "fingerprint");
        when(f.draftSnapshot.getString("paypalOrderId")).thenReturn("PP-DRAFT-1");
        when(f.draftSnapshot.getLong("paymentAmountCentavos")).thenReturn(3525L);
        when(f.draftRef.get()).thenReturn(ApiFutures.immediateFuture(f.draftSnapshot));
        when(f.paypal.captureOrder("PP-DRAFT-1")).thenReturn(new PayPalGateway.CapturedOrder(
                "PP-DRAFT-1", "COMPLETED", new BigDecimal("35.25"), "PHP", "CAPTURE-1"));
        f.runTransaction();
        f.tx.read(f.draftRef, f.draftSnapshot);

        ShopOrderService.CheckoutDraft paid = new ShopOrderService(f.firebase, f.paypal)
                .captureMyCheckoutDraftPayPalOrder(f.customer(), "draft-1",
                        new ShopOrderService.PayPalCaptureRequest("PP-DRAFT-1"));

        assertEquals("PAID", paid.status());
        OrderedTransactionFake.Write update = f.write("update", f.draftRef);
        assertEquals("PAID", update.data().get("status"));
        assertEquals("CAPTURE-1", update.data().get("paypalCaptureId"));
    }

    @Test
    void captureRejectsAUnexpectedAmountWithoutMarkingTheDraftPaid() throws Exception {
        Fixture f = new Fixture();
        f.stubActiveDraft("PAYMENT_PENDING", "fingerprint");
        when(f.draftSnapshot.getString("paypalOrderId")).thenReturn("PP-DRAFT-1");
        when(f.draftSnapshot.getLong("paymentAmountCentavos")).thenReturn(3525L);
        when(f.draftRef.get()).thenReturn(ApiFutures.immediateFuture(f.draftSnapshot));
        when(f.paypal.captureOrder("PP-DRAFT-1")).thenReturn(new PayPalGateway.CapturedOrder(
                "PP-DRAFT-1", "COMPLETED", new BigDecimal("30.00"), "PHP", "CAPTURE-1"));
        f.runTransaction();

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> new ShopOrderService(f.firebase, f.paypal)
                        .captureMyCheckoutDraftPayPalOrder(f.customer(), "draft-1",
                                new ShopOrderService.PayPalCaptureRequest("PP-DRAFT-1")));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        assertTrue(f.tx.writes().isEmpty());
    }

    @Test
    void captureRejectsAPayPalIdThatDoesNotBelongToTheDraft() throws Exception {
        Fixture f = new Fixture();
        f.stubActiveDraft("PAYMENT_PENDING", "fingerprint");
        when(f.draftSnapshot.getString("paypalOrderId")).thenReturn("PP-DRAFT-1");
        when(f.draftRef.get()).thenReturn(ApiFutures.immediateFuture(f.draftSnapshot));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> new ShopOrderService(f.firebase, f.paypal)
                        .captureMyCheckoutDraftPayPalOrder(f.customer(), "draft-1",
                                new ShopOrderService.PayPalCaptureRequest("PP-OTHER")));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        verify(f.paypal, never()).captureOrder(any());
    }

    @Test
    void customerCanReadTheCompletedDraftAndItsFinalOrderId() throws Exception {
        Fixture f = new Fixture();
        f.stubActiveDraft("COMPLETED", "fingerprint");
        when(f.draftSnapshot.getString("orderId")).thenReturn("order-1");
        when(f.draftSnapshot.getString("orderCode")).thenReturn("O-000001");

        ShopOrderService.CheckoutDraft draft = new ShopOrderService(f.firebase)
                .getMyCheckoutDraft(f.customer(), "draft-1");

        assertEquals("COMPLETED", draft.status());
        assertEquals("order-1", draft.orderId());
        assertEquals("O-000001", draft.orderCode());
    }

    @Test
    void captureOnAnAlreadyCompletedCheckoutReturnsTheFinalOrderReference() throws Exception {
        Fixture f = new Fixture();
        f.stubActiveDraft("COMPLETED", "fingerprint");
        when(f.draftSnapshot.getString("orderId")).thenReturn("order-1");
        when(f.draftSnapshot.getString("paypalOrderId")).thenReturn("PP-DRAFT-1");

        ShopOrderService.CheckoutDraft draft = new ShopOrderService(f.firebase, f.paypal)
                .captureMyCheckoutDraftPayPalOrder(f.customer(), "draft-1",
                        new ShopOrderService.PayPalCaptureRequest("PP-DRAFT-1"));

        assertEquals("COMPLETED", draft.status());
        assertEquals("order-1", draft.orderId());
        verify(f.paypal, never()).captureOrder(any());
        assertTrue(f.tx.writes().isEmpty());
    }

    private static final class Fixture {
        final FirebaseAdminTokenVerifier firebase = mock(FirebaseAdminTokenVerifier.class);
        final PayPalGateway paypal = mock(PayPalGateway.class);
        final UserAccountRepository users = mock(UserAccountRepository.class);
        final Firestore db = mock(Firestore.class);
        final CollectionReference shops = mock(CollectionReference.class);
        final CollectionReference services = mock(CollectionReference.class);
        final CollectionReference usersCollection = mock(CollectionReference.class);
        final CollectionReference drafts = mock(CollectionReference.class);
        final CollectionReference locks = mock(CollectionReference.class);
        final CollectionReference orders = mock(CollectionReference.class);
        final CollectionReference requests = mock(CollectionReference.class);
        final DocumentReference shopRef = mock(DocumentReference.class);
        final DocumentReference serviceRef = mock(DocumentReference.class);
        final DocumentReference customerRef = mock(DocumentReference.class);
        final DocumentReference draftRef = mock(DocumentReference.class);
        final DocumentReference lockRef = mock(DocumentReference.class);
        final DocumentReference orderRef = mock(DocumentReference.class);
        final DocumentReference requestRef = mock(DocumentReference.class);
        final DocumentSnapshot shopSnapshot = mock(DocumentSnapshot.class);
        final DocumentSnapshot serviceSnapshot = mock(DocumentSnapshot.class);
        final DocumentSnapshot customerSnapshot = mock(DocumentSnapshot.class);
        final DocumentSnapshot draftSnapshot = mock(DocumentSnapshot.class);
        final DocumentSnapshot lockSnapshot = mock(DocumentSnapshot.class);
        final DocumentSnapshot requestSnapshot = mock(DocumentSnapshot.class);
        final DocumentSnapshot orderSnapshot = mock(DocumentSnapshot.class);
        OrderedTransactionFake tx;

        Fixture() throws Exception {
            when(firebase.firestore()).thenReturn(db);
            when(db.collection("shops")).thenReturn(shops);
            when(db.collection("services")).thenReturn(services);
            when(db.collection("users")).thenReturn(usersCollection);
            when(db.collection("checkoutDrafts")).thenReturn(drafts);
            when(db.collection("checkoutDraftLocks")).thenReturn(locks);
            when(db.collection("orders")).thenReturn(orders);
            when(shops.document("shop-string-A")).thenReturn(shopRef);
            when(shopRef.collection("checkoutDraftRequests")).thenReturn(requests);
            when(requests.document(any(String.class))).thenReturn(requestRef);
            when(services.document("svc-string-A")).thenReturn(serviceRef);
            when(usersCollection.document("customer-1")).thenReturn(customerRef);
            when(drafts.document()).thenReturn(draftRef);
            when(drafts.document("draft-1")).thenReturn(draftRef);
            when(draftRef.getId()).thenReturn("draft-1");
            when(locks.document("customer-1")).thenReturn(lockRef);
            when(orders.document(any(String.class))).thenReturn(orderRef);

            when(shopSnapshot.exists()).thenReturn(true);
            when(shopSnapshot.getString("status")).thenReturn("ACTIVE");
            when(shopSnapshot.getString("name")).thenReturn("Sample Shop");
            when(serviceSnapshot.exists()).thenReturn(true);
            when(serviceSnapshot.getId()).thenReturn("svc-string-A");
            when(serviceSnapshot.getString("shopId")).thenReturn("shop-string-A");
            when(serviceSnapshot.getBoolean("active")).thenReturn(true);
            when(serviceSnapshot.getString("name")).thenReturn("Wash and fold");
            when(serviceSnapshot.getString("unit")).thenReturn("kg");
            when(serviceSnapshot.get("pricePerUnit")).thenReturn(new BigDecimal("15.00"));

            when(customerSnapshot.exists()).thenReturn(true);
            when(customerSnapshot.getBoolean("active")).thenReturn(true);
            when(customerSnapshot.getBoolean("emailVerified")).thenReturn(true);
            when(customerSnapshot.getString("role")).thenReturn("CUSTOMER");
            when(customerSnapshot.getString("normalizedEmail")).thenReturn("customer@example.com");
            when(customerSnapshot.getString("displayName")).thenReturn("Customer");
            when(customerSnapshot.getString("fullName")).thenReturn("Customer");

            when(lockSnapshot.exists()).thenReturn(false);
            when(requestSnapshot.exists()).thenReturn(false);
            when(shopRef.get()).thenReturn(ApiFutures.immediateFuture(shopSnapshot));
            when(draftRef.get()).thenReturn(ApiFutures.immediateFuture(draftSnapshot));
            when(lockRef.get()).thenReturn(ApiFutures.immediateFuture(lockSnapshot));
            when(users.findVerifiedCustomerByEmail("customer@example.com")).thenReturn(Optional.of(
                    new UserAccount("customer-1", "auth-uid-1", "Customer", "customer@example.com",
                            "CUSTOMER", true, null, null)));
            tx = freshTransaction();
            runTransaction();
        }

        private OrderedTransactionFake freshTransaction() {
            OrderedTransactionFake created = new OrderedTransactionFake();
            created.read(shopRef, shopSnapshot).read(serviceRef, serviceSnapshot)
                    .read(customerRef, customerSnapshot).read(draftRef, draftSnapshot)
                    .read(lockRef, lockSnapshot).read(requestRef, requestSnapshot)
                    .read(orderRef, orderSnapshot);
            return created;
        }

        void stubActiveDraft(String status, String fingerprint) {
            when(draftSnapshot.exists()).thenReturn(true);
            when(draftSnapshot.getId()).thenReturn("draft-1");
            when(draftSnapshot.getString("shopId")).thenReturn("shop-string-A");
            when(draftSnapshot.getString("shopName")).thenReturn("Sample Shop");
            when(draftSnapshot.getString("customerUserId")).thenReturn("customer-1");
            when(draftSnapshot.getString("customerUid")).thenReturn("auth-uid-1");
            when(draftSnapshot.getString("customerName")).thenReturn("Customer");
            when(draftSnapshot.getString("customerEmail")).thenReturn("customer@example.com");
            when(draftSnapshot.getString("serviceId")).thenReturn("svc-string-A");
            when(draftSnapshot.getString("serviceName")).thenReturn("Wash and fold");
            when(draftSnapshot.getString("billingType")).thenReturn("PER_KG");
            when(draftSnapshot.getString("quantityUnit")).thenReturn("kg");
            when(draftSnapshot.getString("unit")).thenReturn("kg");
            when(draftSnapshot.getString("currency")).thenReturn("PHP");
            when(draftSnapshot.getString("status")).thenReturn(status);
            when(draftSnapshot.getString("createdByUid")).thenReturn("staff-uid");
            when(draftSnapshot.getString("requestFingerprint")).thenReturn(fingerprint);
            when(draftSnapshot.get("quantity")).thenReturn(new BigDecimal("2.35"));
            when(draftSnapshot.get("serviceSubtotal")).thenReturn(new BigDecimal("35.25"));
            when(draftSnapshot.get("addOnsSubtotal")).thenReturn(new BigDecimal("0.00"));
            when(draftSnapshot.get("totalPrice")).thenReturn(new BigDecimal("35.25"));
            when(draftSnapshot.get("addOns")).thenReturn(List.of());
        }

        void stubLock(String draftId, String customerUserId) {
            when(lockSnapshot.exists()).thenReturn(true);
            when(lockSnapshot.getString("draftId")).thenReturn(draftId);
            when(lockSnapshot.getString("customerUserId")).thenReturn(customerUserId);
            when(lockSnapshot.getString("shopId")).thenReturn("shop-string-A");
        }

        @SuppressWarnings("unchecked")
        void runTransaction() throws Exception {
            when(db.runTransaction(any(Transaction.Function.class))).thenAnswer(invocation -> {
                Transaction.Function<Object> work = invocation.getArgument(0);
                try {
                    return ApiFutures.immediateFuture(work.updateCallback(tx.transaction()));
                } catch (Exception exception) {
                    return ApiFutures.immediateFailedFuture(exception);
                }
            });
        }

        void resetTransaction() throws Exception {
            tx = freshTransaction();
            runTransaction();
        }

        ShopOrderService.CreateOrderRequest onlineRequest(String clientRequestId) {
            return new ShopOrderService.CreateOrderRequest("A Person", "+63 (917) 123-4567", "svc-string-A",
                    new BigDecimal("2.35"), null, List.of(), "", "customer@example.com", "ONLINE", "PAY_NOW",
                    clientRequestId);
        }

        OrderedTransactionFake.Write write(String operation, DocumentReference reference) {
            return tx.writes().stream()
                    .filter(write -> operation.equals(write.operation()) && write.reference() == reference)
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("No " + operation + " write for " + reference));
        }

        FirebasePrincipal staff() {
            return new FirebasePrincipal("staff-uid", "staff@example.com", "Staff", "staff-user-id", "STAFF",
                    "shop-string-A", "ACTIVE");
        }

        FirebasePrincipal customer() {
            return new FirebasePrincipal("customer-uid-1", "customer@example.com", "Customer", "customer-1",
                    "CUSTOMER", null, "ACTIVE");
        }
    }
}
