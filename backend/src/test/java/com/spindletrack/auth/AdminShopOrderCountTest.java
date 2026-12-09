package com.spindletrack.auth;

import com.spindletrack.admin.service.AdminShopService;

import com.spindletrack.welcome.service.RegistrationNotificationService;

import com.spindletrack.security.FirebaseAdminTokenVerifier;

import com.spindletrack.common.util.ShopDocumentPolicy;
import com.spindletrack.common.repository.ShopDocumentRepository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import com.google.api.core.ApiFutures;
import com.google.cloud.firestore.CollectionReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import com.google.cloud.firestore.QuerySnapshot;
import org.junit.jupiter.api.Test;

class AdminShopOrderCountTest {
    @Test
    void listReturnsPerShopOrderCountWithoutReturningOrderData() {
        FirebaseAdminTokenVerifier firebase = mock(FirebaseAdminTokenVerifier.class);
        Firestore db = mock(Firestore.class);
        CollectionReference shops = mock(CollectionReference.class), users = mock(CollectionReference.class), orders = mock(CollectionReference.class);
        QuerySnapshot shopRows = mock(QuerySnapshot.class), userRows = mock(QuerySnapshot.class), orderRows = mock(QuerySnapshot.class);
        QueryDocumentSnapshot shop = mock(QueryDocumentSnapshot.class), order1 = mock(QueryDocumentSnapshot.class), order2 = mock(QueryDocumentSnapshot.class);
        when(firebase.firestore()).thenReturn(db);
        when(db.collection("shops")).thenReturn(shops); when(db.collection("users")).thenReturn(users); when(db.collection("orders")).thenReturn(orders);
        when(shops.get()).thenReturn(ApiFutures.immediateFuture(shopRows)); when(shopRows.getDocuments()).thenReturn(List.of(shop));
        when(users.get()).thenReturn(ApiFutures.immediateFuture(userRows)); when(userRows.getDocuments()).thenReturn(List.of());
        when(shop.getId()).thenReturn("shop-A"); when(shop.getString("name")).thenReturn("A"); when(shop.getString("status")).thenReturn("ACTIVE");
        when(order1.getString("shopId")).thenReturn("shop-A"); when(order2.getString("shopId")).thenReturn("shop-A");
        when(orders.get()).thenReturn(ApiFutures.immediateFuture(orderRows)); when(orderRows.getDocuments()).thenReturn(List.of(order1, order2));

        AdminShopService.PageResult page = new AdminShopService(firebase, mock(ShopDocumentRepository.class), mock(ShopDocumentPolicy.class), mock(RegistrationNotificationService.class)).list(null, null, 0);
        assertEquals(1, page.content().size());
        assertEquals(2, page.content().get(0).orderCount());
    }

    @Test
    void listReturnsZeroWhenShopHasNoOrders() {
        FirebaseAdminTokenVerifier firebase = mock(FirebaseAdminTokenVerifier.class);
        Firestore db = mock(Firestore.class);
        CollectionReference shops = mock(CollectionReference.class), users = mock(CollectionReference.class), orders = mock(CollectionReference.class);
        QuerySnapshot shopRows = mock(QuerySnapshot.class), userRows = mock(QuerySnapshot.class), orderRows = mock(QuerySnapshot.class);
        QueryDocumentSnapshot shop = mock(QueryDocumentSnapshot.class);
        when(firebase.firestore()).thenReturn(db);
        when(db.collection("shops")).thenReturn(shops); when(db.collection("users")).thenReturn(users); when(db.collection("orders")).thenReturn(orders);
        when(shops.get()).thenReturn(ApiFutures.immediateFuture(shopRows)); when(shopRows.getDocuments()).thenReturn(List.of(shop));
        when(users.get()).thenReturn(ApiFutures.immediateFuture(userRows)); when(userRows.getDocuments()).thenReturn(List.of());
        when(shop.getId()).thenReturn("shop-empty"); when(shop.getString("name")).thenReturn("Empty shop");
        when(shop.getString("status")).thenReturn("ACTIVE");
        when(orders.get()).thenReturn(ApiFutures.immediateFuture(orderRows)); when(orderRows.getDocuments()).thenReturn(List.of());

        AdminShopService.PageResult page = new AdminShopService(firebase, mock(ShopDocumentRepository.class), mock(ShopDocumentPolicy.class), mock(RegistrationNotificationService.class)).list(null, null, 0);
        assertEquals(0, page.content().get(0).orderCount());
    }
}
