package com.spindletrack.common.repository;

import java.util.List;

/** Mirrors only the live order stage and payment status into Realtime Database. */
public interface OrderStatusStore {
    void publish(String orderId, String shopId, String customerId, String customerUid, String stage, String status);

    void ensure(String orderId, String shopId, String customerId, String customerUid, String stage, String status);

    void remove(String orderId);

    void removeCustomerLink(List<String> orderIds);
}
