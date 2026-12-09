package com.spindletrack.auth;

import com.spindletrack.payment.paypal.PayPalGateway;

import com.spindletrack.security.FirebaseAdminTokenVerifier;
import com.spindletrack.security.FirebasePrincipal;

import com.spindletrack.common.service.ShopOrderService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Date;
import java.util.Map;

import com.google.api.core.ApiFutures;
import com.google.cloud.firestore.CollectionReference;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Transaction;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class ShopOrderPaymentSyncTest {

    @Test
    void approvedPaymentIsCapturedAndRecordedOnce() throws Exception {
        Fixture f = new Fixture();
        when(f.gateway.getOrder("PP-123")).thenReturn(snapshot("APPROVED", "123.45", "PHP", "order-A", null));
        when(f.gateway.captureOrder("PP-123")).thenReturn(captured("123.45", "PHP", "CAP-1"));

        ShopOrderService.PaymentSyncResult result = f.service().syncShopPayPalPayment(f.staff(), "order-A");

        assertEquals("PAID", result.paymentStatus());
        assertEquals("COMPLETED", result.paypalStatus());
        verify(f.gateway, times(1)).captureOrder("PP-123");
        verify(f.tx).update(eq(f.order), argThat(values -> "PAID".equals(values.get("paymentStatus"))
                && "PAYPAL".equals(values.get("paymentMethod"))));
        verify(f.tx).update(eq(f.paymentRecord), argThat(values -> "PAID".equals(values.get("status"))
                && "CAP-1".equals(values.get("externalPaymentId"))));
    }

    @Test
    void completedPaymentIsRecordedWithoutCapturing() throws Exception {
        Fixture f = new Fixture();
        when(f.gateway.getOrder("PP-123")).thenReturn(snapshot("COMPLETED", "123.45", "PHP", "order-A", "CAP-9"));

        ShopOrderService.PaymentSyncResult result = f.service().syncShopPayPalPayment(f.staff(), "order-A");

        assertEquals("PAID", result.paymentStatus());
        verify(f.gateway, never()).captureOrder(any());
        verify(f.tx).update(eq(f.order), argThat(values -> "PAID".equals(values.get("paymentStatus"))
                && "CAP-9".equals(values.get("paypalCaptureId"))));
    }

    @Test
    void createdOrderStaysPendingOnline() throws Exception {
        Fixture f = new Fixture();
        when(f.gateway.getOrder("PP-123")).thenReturn(snapshot("CREATED", "123.45", "PHP", "order-A", null));

        ShopOrderService.PaymentSyncResult result = f.service().syncShopPayPalPayment(f.staff(), "order-A");

        assertEquals("PENDING_ONLINE", result.paymentStatus());
        assertEquals("CREATED", result.paypalStatus());
        verify(f.gateway, never()).captureOrder(any());
        verify(f.tx, never()).update(eq(f.order), argThat(values -> "PAID".equals(values.get("paymentStatus"))));
    }

    @Test
    void snapshotAmountMismatchIsRejected() throws Exception {
        Fixture f = new Fixture();
        when(f.gateway.getOrder("PP-123")).thenReturn(snapshot("COMPLETED", "120.00", "PHP", "order-A", "CAP-9"));

        ShopOrderService.PaymentSyncResult result = f.service().syncShopPayPalPayment(f.staff(), "order-A");

        assertEquals("PENDING_ONLINE", result.paymentStatus());
        verify(f.tx, never()).update(eq(f.order), argThat(values -> "PAID".equals(values.get("paymentStatus"))));
    }

    @Test
    void capturedAmountMismatchAfterApprovalIsRejected() throws Exception {
        Fixture f = new Fixture();
        when(f.gateway.getOrder("PP-123")).thenReturn(snapshot("APPROVED", "123.45", "PHP", "order-A", null));
        when(f.gateway.captureOrder("PP-123")).thenReturn(captured("120.00", "PHP", "CAP-1"));

        ShopOrderService.PaymentSyncResult result = f.service().syncShopPayPalPayment(f.staff(), "order-A");

        assertEquals("PENDING_ONLINE", result.paymentStatus());
        verify(f.tx, never()).update(eq(f.order), argThat(values -> "PAID".equals(values.get("paymentStatus"))));
    }

    @Test
    void snapshotCurrencyMismatchIsRejected() throws Exception {
        Fixture f = new Fixture();
        when(f.gateway.getOrder("PP-123")).thenReturn(snapshot("COMPLETED", "123.45", "USD", "order-A", "CAP-9"));

        ShopOrderService.PaymentSyncResult result = f.service().syncShopPayPalPayment(f.staff(), "order-A");

        assertEquals("PENDING_ONLINE", result.paymentStatus());
        verify(f.tx, never()).update(eq(f.order), argThat(values -> "PAID".equals(values.get("paymentStatus"))));
    }

    @Test
    void snapshotReferenceForAnotherOrderIsRejected() throws Exception {
        Fixture f = new Fixture();
        when(f.gateway.getOrder("PP-123")).thenReturn(snapshot("COMPLETED", "123.45", "PHP", "other-order", "CAP-9"));

        ShopOrderService.PaymentSyncResult result = f.service().syncShopPayPalPayment(f.staff(), "order-A");

        assertEquals("PENDING_ONLINE", result.paymentStatus());
        verify(f.tx, never()).update(eq(f.order), argThat(values -> "PAID".equals(values.get("paymentStatus"))));
    }

    @Test
    void alreadyPaidOrderReturnsPaidWithoutCallingPayPal() throws Exception {
        Fixture f = new Fixture();
        when(f.orderSnapshot.getString("paymentStatus")).thenReturn("PAID");

        ShopOrderService.PaymentSyncResult result = f.service().syncShopPayPalPayment(f.staff(), "order-A");

        assertEquals("PAID", result.paymentStatus());
        verifyNoInteractions(f.gateway);
        verify(f.tx, never()).update(any(DocumentReference.class), any(Map.class));
    }

    @Test
    void alreadyCapturedOrderIsTreatedAsSuccessAfterRefetch() throws Exception {
        Fixture f = new Fixture();
        when(f.gateway.getOrder("PP-123")).thenReturn(
                snapshot("APPROVED", "123.45", "PHP", "order-A", null),
                snapshot("COMPLETED", "123.45", "PHP", "order-A", "CAP-7"));
        when(f.gateway.captureOrder("PP-123")).thenThrow(new PayPalGateway.AlreadyCapturedException());

        ShopOrderService.PaymentSyncResult result = f.service().syncShopPayPalPayment(f.staff(), "order-A");

        assertEquals("PAID", result.paymentStatus());
        verify(f.gateway, times(1)).captureOrder("PP-123");
        verify(f.gateway, times(2)).getOrder("PP-123");
        verify(f.tx).update(eq(f.order), argThat(values -> "PAID".equals(values.get("paymentStatus"))
                && "CAP-7".equals(values.get("paypalCaptureId"))));
    }

    @Test
    void recentSyncAttemptIsThrottledWithoutCallingPayPal() throws Exception {
        Fixture f = new Fixture();
        when(f.orderSnapshot.get("paymentSyncAttemptedAt"))
                .thenReturn(Date.from(Instant.now().minusSeconds(1)));

        ShopOrderService.PaymentSyncResult result = f.service().syncShopPayPalPayment(f.staff(), "order-A");

        assertEquals("PENDING_ONLINE", result.paymentStatus());
        verifyNoInteractions(f.gateway);
    }

    @Test
    void staffOfAnotherShopCannotSyncAndNoPayPalCallHappens() throws Exception {
        Fixture f = new Fixture();
        FirebasePrincipal otherShopStaff = new FirebasePrincipal(
                "s2", "s2@example.com", "Other", "u2", "STAFF", "shop-B", "ACTIVE");

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> f.service().syncShopPayPalPayment(otherShopStaff, "order-A"));

        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
        verifyNoInteractions(f.gateway);
    }

    @Test
    void customerOfAnotherOrderCannotSync() throws Exception {
        Fixture f = new Fixture();

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> f.service().syncCustomerPayPalPayment(f.customer("cust-2"), "order-A"));

        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
        verifyNoInteractions(f.gateway);
    }

    @Test
    void customerOwnsOrderAndCanSync() throws Exception {
        Fixture f = new Fixture();
        when(f.gateway.getOrder("PP-123")).thenReturn(snapshot("COMPLETED", "123.45", "PHP", "order-A", "CAP-9"));

        ShopOrderService.PaymentSyncResult result = f.service().syncCustomerPayPalPayment(f.customer("cust-1"), "order-A");

        assertEquals("PAID", result.paymentStatus());
    }

    @Test
    void nonCustomerRolesCannotUseCustomerSync() throws Exception {
        Fixture f = new Fixture();

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> f.service().syncCustomerPayPalPayment(f.staff(), "order-A"));

        assertEquals(HttpStatus.FORBIDDEN, error.getStatusCode());
        verifyNoInteractions(f.gateway);
    }

    private static PayPalGateway.OrderSnapshot snapshot(String status, String amount, String currency,
            String reference, String captureId) {
        return new PayPalGateway.OrderSnapshot("PP-123", status, new BigDecimal(amount), currency, reference, captureId);
    }

    private static PayPalGateway.CapturedOrder captured(String amount, String currency, String captureId) {
        return new PayPalGateway.CapturedOrder("PP-123", "COMPLETED", new BigDecimal(amount), currency, captureId);
    }

    private static final class Fixture {
        final FirebaseAdminTokenVerifier firebase = mock(FirebaseAdminTokenVerifier.class);
        final Firestore db = mock(Firestore.class);
        final CollectionReference shops = mock(CollectionReference.class);
        final CollectionReference orders = mock(CollectionReference.class);
        final CollectionReference payments = mock(CollectionReference.class);
        final DocumentReference shop = mock(DocumentReference.class);
        final DocumentReference order = mock(DocumentReference.class);
        final DocumentReference paymentRecord = mock(DocumentReference.class);
        final DocumentSnapshot shopSnapshot = mock(DocumentSnapshot.class);
        final DocumentSnapshot orderSnapshot = mock(DocumentSnapshot.class);
        final Transaction tx = mock(Transaction.class);
        final PayPalGateway gateway = mock(PayPalGateway.class);

        Fixture() throws Exception {
            when(firebase.firestore()).thenReturn(db);
            when(db.collection("shops")).thenReturn(shops);
            when(db.collection("orders")).thenReturn(orders);
            when(db.collection("payments")).thenReturn(payments);
            when(shops.document("shop-A")).thenReturn(shop);
            when(orders.document("order-A")).thenReturn(order);
            when(payments.document("payment-doc-A")).thenReturn(paymentRecord);
            when(order.getId()).thenReturn("order-A");
            when(order.get()).thenReturn(ApiFutures.immediateFuture(orderSnapshot));
            when(shop.get()).thenReturn(ApiFutures.immediateFuture(shopSnapshot));
            when(shopSnapshot.exists()).thenReturn(true);
            when(shopSnapshot.getString("status")).thenReturn("ACTIVE");
            when(orderSnapshot.exists()).thenReturn(true);
            when(orderSnapshot.getId()).thenReturn("order-A");
            when(orderSnapshot.getString("shopId")).thenReturn("shop-A");
            when(orderSnapshot.getString("orderCode")).thenReturn("O-000001");
            when(orderSnapshot.getString("customerUserId")).thenReturn("cust-1");
            when(orderSnapshot.getString("paymentStatus")).thenReturn("PENDING");
            when(orderSnapshot.getString("paymentMethod")).thenReturn("PAYPAL");
            when(orderSnapshot.getString("paypalOrderId")).thenReturn("PP-123");
            when(orderSnapshot.getString("paymentLinkId")).thenReturn("PP-123");
            when(orderSnapshot.getString("paymentOrderIdReference")).thenReturn("order-A");
            when(orderSnapshot.getLong("paymentAmountCentavos")).thenReturn(12345L);
            when(orderSnapshot.getString("paymentRecordId")).thenReturn("payment-doc-A");
            when(orderSnapshot.get("totalPrice")).thenReturn(new BigDecimal("123.45"));
            when(tx.get(any(DocumentReference.class))).thenAnswer(invocation -> {
                DocumentReference ref = invocation.getArgument(0);
                if (ref == shop) return ApiFutures.immediateFuture(shopSnapshot);
                return ApiFutures.immediateFuture(orderSnapshot);
            });
            when(db.runTransaction(any(Transaction.Function.class))).thenAnswer(invocation -> {
                Transaction.Function<Object> work = invocation.getArgument(0);
                try {
                    return ApiFutures.immediateFuture(work.updateCallback(tx));
                } catch (Exception exception) {
                    return ApiFutures.immediateFailedFuture(exception);
                }
            });
        }

        ShopOrderService service() {
            return new ShopOrderService(firebase, gateway);
        }

        FirebasePrincipal staff() {
            return new FirebasePrincipal("staff-uid", "staff@example.com", "Staff Display", "staff-user", "STAFF", "shop-A", "ACTIVE");
        }

        FirebasePrincipal customer(String userId) {
            return new FirebasePrincipal("cust-uid-" + userId, userId + "@example.com", "Customer", userId, "CUSTOMER", null, null);
        }
    }
}
