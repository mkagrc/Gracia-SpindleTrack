package com.spindletrack.common.service;

import com.spindletrack.common.model.LaundryStage;
import com.spindletrack.common.repository.OrderStatusStore;
import com.spindletrack.common.util.OrderedTransactionFake;
import com.spindletrack.security.FirebaseAdminTokenVerifier;
import com.spindletrack.security.FirebasePrincipal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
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
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class ShopOrderEditDeleteTest {

    @Test
    void editRecalculatesTotalsFromTheCatalogAndWritesAnAuditEntry() throws Exception {
        Fixture f = new Fixture();
        f.stubOrder("RECEIVED", "UNPAID", List.of());
        f.tx.read(f.shopRef, f.shopSnapshot).read(f.orderRef, f.orderSnapshot).read(f.serviceRef, f.serviceSnapshot);
        OrderStatusStore statuses = mock(OrderStatusStore.class);

        ShopOrderService.UpdateOrderRequest request = new ShopOrderService.UpdateOrderRequest(
                "  New Name  ", "0917 111 2222", "svc-string-A", new BigDecimal("3.00"), null, List.of(), "edited notes");
        ShopOrderService.OrderSummary result = new ShopOrderService(f.firebase, null, null, statuses)
                .updateOrder(f.staff(), "order-id-X", request);

        assertEquals("New Name", result.customerName());
        assertEquals("09171112222", result.mobile());
        assertEquals(new BigDecimal("45.00"), result.totalPrice());
        assertEquals("edited notes", result.notes());
        assertEquals(LaundryStage.RECEIVED, result.stage());

        OrderedTransactionFake.Write orderUpdate = f.write("update", f.orderRef);
        assertEquals(4500L, orderUpdate.data().get("totalPriceCentavos"));
        assertEquals(0, new BigDecimal(orderUpdate.data().get("total").toString()).compareTo(new BigDecimal("45.00")));
        assertEquals("New Name", orderUpdate.data().get("customerName"));
        assertEquals("edited notes", orderUpdate.data().get("notes"));

        OrderedTransactionFake.Write auditWrite = f.write("create", f.auditRef);
        assertEquals("EDIT", auditWrite.data().get("action"));
        assertEquals("staff-uid", auditWrite.data().get("changedByUid"));
        Object changes = auditWrite.data().get("changes");
        assertTrue(changes instanceof List<?> rows && !rows.isEmpty());

        f.write("create", f.priceLogRef);
        verify(statuses).publish("order-id-X", "shop-string-A", "customer-1", null, "RECEIVED", "UNPAID");
    }

    @Test
    void editIsBlockedWhenTheOrderIsPaid() throws Exception {
        assertEditBlocked("RECEIVED", "PAID");
    }

    @Test
    void editIsBlockedWhenTheOrderIsClaimed() throws Exception {
        assertEditBlocked("CLAIMED", "UNPAID");
    }

    @Test
    void editIsBlockedWhileAPayPalPaymentIsInProgress() throws Exception {
        assertEditBlocked("RECEIVED", "PENDING");
    }

    private static void assertEditBlocked(String stage, String paymentStatus) throws Exception {
        Fixture f = new Fixture();
        f.stubOrder(stage, paymentStatus, List.of());
        f.tx.read(f.shopRef, f.shopSnapshot).read(f.orderRef, f.orderSnapshot).read(f.serviceRef, f.serviceSnapshot);
        ShopOrderService.UpdateOrderRequest request = new ShopOrderService.UpdateOrderRequest(
                "A Person", "0917 123 4567", "svc-string-A", new BigDecimal("3.00"), null, List.of(), "");

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> new ShopOrderService(f.firebase).updateOrder(f.staff(), "order-id-X", request));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        assertTrue(f.tx.writes().isEmpty());
    }

    @Test
    void editRestoresAndReappliesTrackedAddOnStock() throws Exception {
        Fixture f = new Fixture();
        List<Map<String, Object>> previousAddOns = List.of(Map.of(
                "id", "addon-A", "name", "Detergent sachet", "unit", "sachet",
                "unitPrice", 2.50, "quantity", 2, "lineTotal", 5.00));
        f.stubOrder("RECEIVED", "UNPAID", previousAddOns);
        f.stubAddOn(5, 1);
        f.tx.read(f.shopRef, f.shopSnapshot).read(f.orderRef, f.orderSnapshot)
                .read(f.serviceRef, f.serviceSnapshot).read(f.addOnRef, f.addOnSnapshot);

        ShopOrderService.UpdateOrderRequest request = new ShopOrderService.UpdateOrderRequest(
                "A Person", "0917 123 4567", "svc-string-A", new BigDecimal("3.00"), null,
                List.of(new ShopOrderService.AddOnSelection("addon-A", 3)), "");

        ShopOrderService.OrderSummary result = new ShopOrderService(f.firebase)
                .updateOrder(f.staff(), "order-id-X", request);

        assertEquals(new BigDecimal("52.50"), result.totalPrice());
        OrderedTransactionFake.Write stockUpdate = f.write("update", f.addOnRef);
        assertEquals(Integer.valueOf(4), stockUpdate.data().get("stockOnHand"));
    }

    @Test
    void softDeleteHidesTheOrderFromStaffListsAndDetail() throws Exception {
        Fixture f = new Fixture();
        Query query = mock(Query.class);
        QuerySnapshot rows = mock(QuerySnapshot.class);
        QueryDocumentSnapshot active = mock(QueryDocumentSnapshot.class);
        QueryDocumentSnapshot deleted = mock(QueryDocumentSnapshot.class);
        when(f.orders.whereEqualTo("shopId", "shop-string-A")).thenReturn(query);
        when(query.get()).thenReturn(ApiFutures.immediateFuture(rows));
        when(rows.getDocuments()).thenReturn(List.of(active, deleted));
        when(active.getId()).thenReturn("active-order");
        when(active.getString("shopId")).thenReturn("shop-string-A");
        when(active.getString("stage")).thenReturn("RECEIVED");
        when(active.get("kilos")).thenReturn(new BigDecimal("1.00"));
        when(active.get("totalPriceCentavos")).thenReturn(1500L);
        when(deleted.getId()).thenReturn("deleted-order");
        when(deleted.getString("shopId")).thenReturn("shop-string-A");
        when(deleted.getString("stage")).thenReturn("RECEIVED");
        when(deleted.get("deletedAt")).thenReturn("2026-12-01T00:00:00Z");

        ShopOrderService.OrdersPage page = new ShopOrderService(f.firebase).list(f.owner(), null, null, 0);

        assertEquals(1L, page.totalElements());
        assertEquals("active-order", page.content().get(0).id());

        when(f.orderSnapshot.exists()).thenReturn(true);
        when(f.orderSnapshot.getString("shopId")).thenReturn("shop-string-A");
        when(f.orderSnapshot.get("deletedAt")).thenReturn("2026-12-01T00:00:00Z");
        when(f.orderRef.get()).thenReturn(ApiFutures.immediateFuture(f.orderSnapshot));
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ResponseStatusException.class,
                () -> new ShopOrderService(f.firebase).get(f.staff(), "order-id-X")).getStatusCode());
    }

    @Test
    void deleteMarksTheOrderWritesAuditAndRemovesTheLiveStatusNode() throws Exception {
        Fixture f = new Fixture();
        f.stubOrder("READY", "UNPAID", List.of());
        f.tx.read(f.shopRef, f.shopSnapshot).read(f.orderRef, f.orderSnapshot);
        OrderStatusStore statuses = mock(OrderStatusStore.class);

        new ShopOrderService(f.firebase, null, null, statuses).deleteOrder(f.staff(), "order-id-X",
                new ShopOrderService.DeleteOrderRequest("Duplicate entry"));

        OrderedTransactionFake.Write orderUpdate = f.write("update", f.orderRef);
        assertNotNull(orderUpdate.data().get("deletedAt"));
        assertEquals("staff-uid", orderUpdate.data().get("deletedBy"));
        assertEquals("Duplicate entry", orderUpdate.data().get("deletionReason"));
        OrderedTransactionFake.Write auditWrite = f.write("create", f.auditRef);
        assertEquals("DELETE", auditWrite.data().get("action"));
        assertEquals("Duplicate entry", auditWrite.data().get("reason"));
        verify(statuses).remove("order-id-X");
    }

    @Test
    void aFailedLiveStatusRemovalDoesNotBreakTheDelete() throws Exception {
        Fixture f = new Fixture();
        f.stubOrder("READY", "UNPAID", List.of());
        f.tx.read(f.shopRef, f.shopSnapshot).read(f.orderRef, f.orderSnapshot);
        OrderStatusStore statuses = mock(OrderStatusStore.class);
        doThrow(new IllegalStateException("Realtime Database down")).when(statuses).remove("order-id-X");

        ShopOrderService.OrderSummary deleted = new ShopOrderService(f.firebase, null, null, statuses)
                .deleteOrder(f.staff(), "order-id-X", new ShopOrderService.DeleteOrderRequest(""));

        assertEquals("order-id-X", deleted.id());
        f.write("update", f.orderRef);
    }

    private static final class Fixture {
        final FirebaseAdminTokenVerifier firebase = mock(FirebaseAdminTokenVerifier.class);
        final Firestore db = mock(Firestore.class);
        final CollectionReference shops = mock(CollectionReference.class);
        final CollectionReference services = mock(CollectionReference.class);
        final CollectionReference orders = mock(CollectionReference.class);
        final CollectionReference addOns = mock(CollectionReference.class);
        final DocumentReference shopRef = mock(DocumentReference.class);
        final DocumentReference serviceRef = mock(DocumentReference.class);
        final DocumentReference orderRef = mock(DocumentReference.class);
        final DocumentReference addOnRef = mock(DocumentReference.class);
        final DocumentReference priceLogRef = mock(DocumentReference.class);
        final DocumentReference auditRef = mock(DocumentReference.class);
        final CollectionReference priceLogCollection = mock(CollectionReference.class);
        final CollectionReference auditCollection = mock(CollectionReference.class);
        final DocumentSnapshot shopSnapshot = mock(DocumentSnapshot.class);
        final DocumentSnapshot serviceSnapshot = mock(DocumentSnapshot.class);
        final DocumentSnapshot orderSnapshot = mock(DocumentSnapshot.class);
        final DocumentSnapshot addOnSnapshot = mock(DocumentSnapshot.class);
        final OrderedTransactionFake tx = new OrderedTransactionFake();

        Fixture() throws Exception {
            when(firebase.firestore()).thenReturn(db);
            when(db.collection("shops")).thenReturn(shops);
            when(db.collection("services")).thenReturn(services);
            when(db.collection("orders")).thenReturn(orders);
            when(db.collection("addOns")).thenReturn(addOns);
            when(shops.document("shop-string-A")).thenReturn(shopRef);
            when(shopRef.get()).thenReturn(ApiFutures.immediateFuture(shopSnapshot));
            when(services.document("svc-string-A")).thenReturn(serviceRef);
            when(orders.document("order-id-X")).thenReturn(orderRef);
            when(addOns.document("addon-A")).thenReturn(addOnRef);
            when(orderRef.collection("priceLog")).thenReturn(priceLogCollection);
            when(priceLogCollection.document()).thenReturn(priceLogRef);
            when(orderRef.collection("auditLog")).thenReturn(auditCollection);
            when(auditCollection.document()).thenReturn(auditRef);
            when(shopSnapshot.exists()).thenReturn(true);
            when(shopSnapshot.getString("status")).thenReturn("ACTIVE");
            when(serviceSnapshot.exists()).thenReturn(true);
            when(serviceSnapshot.getId()).thenReturn("svc-string-A");
            when(serviceSnapshot.getString("shopId")).thenReturn("shop-string-A");
            when(serviceSnapshot.getBoolean("active")).thenReturn(true);
            when(serviceSnapshot.getString("name")).thenReturn("Wash and fold");
            when(serviceSnapshot.getString("unit")).thenReturn("kg");
            when(serviceSnapshot.get("pricePerUnit")).thenReturn(new BigDecimal("15.00"));
            when(orderSnapshot.exists()).thenReturn(true);
            when(orderSnapshot.getId()).thenReturn("order-id-X");
            when(orderSnapshot.getString("orderCode")).thenReturn("O-000001");
            when(db.runTransaction(any(Transaction.Function.class))).thenAnswer(invocation -> {
                Transaction.Function<Object> work = invocation.getArgument(0);
                try {
                    return ApiFutures.immediateFuture(work.updateCallback(tx.transaction()));
                } catch (Exception exception) {
                    return ApiFutures.immediateFailedFuture(exception);
                }
            });
        }

        void stubOrder(String stage, String paymentStatus, List<Map<String, Object>> addOns) {
            when(orderSnapshot.getString("shopId")).thenReturn("shop-string-A");
            when(orderSnapshot.getString("stage")).thenReturn(stage);
            when(orderSnapshot.getString("paymentStatus")).thenReturn(paymentStatus);
            when(orderSnapshot.getString("customerName")).thenReturn("A Person");
            when(orderSnapshot.getString("mobile")).thenReturn("639171234567");
            when(orderSnapshot.getString("customerUserId")).thenReturn("customer-1");
            when(orderSnapshot.getString("serviceId")).thenReturn("svc-string-A");
            when(orderSnapshot.getString("serviceName")).thenReturn("Wash and fold");
            when(orderSnapshot.getString("notes")).thenReturn("");
            when(orderSnapshot.getString("createdBy")).thenReturn("staff-user-id");
            when(orderSnapshot.get("kilos")).thenReturn(new BigDecimal("2.00"));
            when(orderSnapshot.get("totalPriceCentavos")).thenReturn(3000L);
            when(orderSnapshot.get("addOns")).thenReturn(addOns);
        }

        void stubAddOn(int stock, int deductionPerUnit) {
            when(addOnSnapshot.exists()).thenReturn(true);
            when(addOnSnapshot.getString("shopId")).thenReturn("shop-string-A");
            when(addOnSnapshot.getString("itemName")).thenReturn("Detergent sachet");
            when(addOnSnapshot.getString("category")).thenReturn("Detergent");
            when(addOnSnapshot.getString("unit")).thenReturn("sachet");
            when(addOnSnapshot.get("addOnPriceCentavos")).thenReturn(250L);
            when(addOnSnapshot.getLong("stockOnHand")).thenReturn((long) stock);
            when(addOnSnapshot.getLong("stockDeductionPerUnit")).thenReturn((long) deductionPerUnit);
            when(addOnSnapshot.getBoolean("trackStock")).thenReturn(true);
            when(addOnSnapshot.getBoolean("active")).thenReturn(true);
        }

        OrderedTransactionFake.Write write(String operation, DocumentReference reference) {
            return tx.writes().stream()
                    .filter(w -> operation.equals(w.operation()) && w.reference() == reference)
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("No " + operation + " write for " + reference));
        }

        FirebasePrincipal staff() {
            return new FirebasePrincipal("staff-uid", "staff@example.com", "Staff", "staff-user-id", "STAFF",
                    "shop-string-A", "ACTIVE");
        }

        FirebasePrincipal owner() {
            return new FirebasePrincipal("owner-uid", "owner@example.com", "Owner", "owner-user-id", "OWNER",
                    "shop-string-A", "ACTIVE");
        }
    }
}
