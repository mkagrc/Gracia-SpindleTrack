package com.spindletrack.payment.paypal;

import java.math.BigDecimal;

public interface PayPalGateway {
    record CreatedOrder(String id, String approvalUrl, BigDecimal amount, String currency) {}
    record CapturedOrder(String id, String status, BigDecimal amount, String currency, String captureId) {}
    record OrderSnapshot(String id, String status, BigDecimal amount, String currency, String reference, String captureId) {}

    /** Raised when PayPal reports ORDER_ALREADY_CAPTURED for a capture request. */
    class AlreadyCapturedException extends RuntimeException {
        public AlreadyCapturedException() {
            super("PayPal order was already captured.");
        }
    }

    CreatedOrder createOrder(BigDecimal amount, String orderId, String orderCode);
    CapturedOrder captureOrder(String paypalOrderId);

    default String getOrderStatus(String paypalOrderId) {
        return "CREATED";
    }

    default OrderSnapshot getOrder(String paypalOrderId) {
        return new OrderSnapshot(paypalOrderId, getOrderStatus(paypalOrderId), null, null, null, null);
    }
}
