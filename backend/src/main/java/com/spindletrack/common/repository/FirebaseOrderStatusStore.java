package com.spindletrack.common.repository;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.MutableData;
import com.google.firebase.database.ServerValue;
import com.google.firebase.database.Transaction;
import com.spindletrack.security.FirebaseAdminTokenVerifier;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Repository;

@Repository
public class FirebaseOrderStatusStore implements OrderStatusStore {
    private static final Logger log = LoggerFactory.getLogger(FirebaseOrderStatusStore.class);
    private static final String NODE = "orderStatus";

    private final FirebaseAdminTokenVerifier firebase;

    public FirebaseOrderStatusStore(FirebaseAdminTokenVerifier firebase) {
        this.firebase = firebase;
    }

    @Override
    public void publish(String orderId, String shopId, String customerId, String customerUid, String stage,
            String status) {
        if (isBlank(orderId) || isBlank(stage)) return;
        try {
            var write = reference(orderId).setValueAsync(values(shopId, customerId, customerUid, stage, status));
            write.addListener(() -> {
                try {
                    write.get();
                } catch (Exception exception) {
                    log.warn("Could not mirror order status for {}.", orderId);
                }
            }, Runnable::run);
        } catch (RuntimeException exception) {
            log.warn("Could not mirror order status for {} ({}).", orderId, exception.getClass().getSimpleName());
        }
    }

    @Override
    public void ensure(String orderId, String shopId, String customerId, String customerUid, String stage,
            String status) {
        if (isBlank(orderId) || isBlank(stage)) return;
        try {
            Map<String, Object> values = values(shopId, customerId, customerUid, stage, status);
            reference(orderId).runTransaction(new Transaction.Handler() {
                @Override
                public Transaction.Result doTransaction(MutableData current) {
                    if (current.getValue() == null) {
                        current.setValue(values);
                        return Transaction.success(current);
                    }
                    if (!isBlank(customerUid) && current.child("customerUid").getValue() == null) {
                        current.child("customerUid").setValue(customerUid);
                    }
                    if (!isBlank(customerId) && current.child("customerId").getValue() == null) {
                        current.child("customerId").setValue(customerId);
                    }
                    return Transaction.success(current);
                }

                @Override
                public void onComplete(DatabaseError error, boolean committed, DataSnapshot snapshot) {
                    if (error != null) log.warn("Could not create the order status node for {}.", orderId);
                }
            });
        } catch (RuntimeException exception) {
            log.warn("Could not create the order status node for {} ({}).", orderId,
                    exception.getClass().getSimpleName());
        }
    }

    @Override
    public void remove(String orderId) {
        if (isBlank(orderId)) return;
        try {
            var removal = reference(orderId).removeValueAsync();
            removal.addListener(() -> {
                try {
                    removal.get();
                } catch (Exception exception) {
                    log.warn("Could not remove the order status node for {}.", orderId);
                }
            }, Runnable::run);
        } catch (RuntimeException exception) {
            log.warn("Could not remove the order status node for {} ({}).", orderId,
                    exception.getClass().getSimpleName());
        }
    }

    @Override
    public void removeCustomerLink(List<String> orderIds) {
        if (orderIds == null || orderIds.isEmpty()) return;
        try {
            for (String orderId : orderIds) {
                if (isBlank(orderId)) continue;
                Map<String, Object> clearLinks = new HashMap<>();
                clearLinks.put("customerId", null);
                clearLinks.put("customerUid", null);
                var removal = reference(orderId).updateChildrenAsync(clearLinks);
                removal.addListener(() -> {
                    try {
                        removal.get();
                    } catch (Exception exception) {
                        log.warn("Could not clear the customer link for order status {}.", orderId);
                    }
                }, Runnable::run);
            }
        } catch (RuntimeException exception) {
            log.warn("Could not clear anonymized customer links from order status nodes ({}).",
                    exception.getClass().getSimpleName());
        }
    }

    private DatabaseReference reference(String orderId) {
        return firebase.realtimeDatabase().getReference(NODE).child(orderId);
    }

    private static Map<String, Object> values(String shopId, String customerId, String customerUid, String stage,
            String status) {
        Map<String, Object> values = new HashMap<>();
        values.put("stage", stage);
        values.put("status", status == null ? "UNPAID" : status);
        values.put("shopId", shopId);
        if (!isBlank(customerId)) values.put("customerId", customerId);
        if (!isBlank(customerUid)) values.put("customerUid", customerUid);
        values.put("updatedAt", ServerValue.TIMESTAMP);
        return values;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
