package com.spindletrack.customer.controller;

import com.spindletrack.security.FirebasePrincipal;

import com.spindletrack.common.service.ShopRatingService;
import com.spindletrack.common.service.ShopOrderService;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/me/orders")
@PreAuthorize("hasRole('CUSTOMER')")
public class CustomerOrderController {
    private final ShopOrderService orders;
    private final ShopRatingService ratings;

    public CustomerOrderController(ShopOrderService orders, ShopRatingService ratings) {
        this.orders = orders;
        this.ratings = ratings;
    }

    @GetMapping
    public ShopOrderService.CustomerOrdersPage list(@AuthenticationPrincipal FirebasePrincipal principal,
            @RequestParam(defaultValue = "0") int page) {
        return orders.listMyOrders(principal, page);
    }

    @GetMapping("/{orderId}")
    public ShopOrderService.CustomerOrderDetail get(@PathVariable String orderId,
            @AuthenticationPrincipal FirebasePrincipal principal) {
        return orders.getMyOrder(principal, orderId);
    }

    @PostMapping("/{orderId}/payments/paypal-order")
    public ShopOrderService.PayPalOrderResult createPayPalOrder(@PathVariable String orderId,
            @RequestBody(required = false) ShopOrderService.PayPalOrderRequest request,
            @AuthenticationPrincipal FirebasePrincipal principal) {
        return orders.createCustomerPayPalOrder(principal, orderId, request);
    }

    @PostMapping("/{orderId}/payments/paypal-capture")
    public ShopOrderService.OrderSummary capturePayPalOrder(@PathVariable String orderId,
            @RequestBody(required = false) ShopOrderService.PayPalCaptureRequest request,
            @AuthenticationPrincipal FirebasePrincipal principal) {
        return orders.captureCustomerPayPalOrder(principal, orderId, request);
    }

    @PostMapping("/{orderId}/payments/paypal-sync")
    public ShopOrderService.PaymentSyncResult syncPayPalPayment(@PathVariable String orderId,
            @AuthenticationPrincipal FirebasePrincipal principal) {
        return orders.syncCustomerPayPalPayment(principal, orderId);
    }

    /** The customer's existing rating for this claimed order, or 204 when there is none. */
    @GetMapping("/{orderId}/rating")
    public ResponseEntity<ShopRatingService.RatingView> getRating(@PathVariable String orderId,
            @AuthenticationPrincipal FirebasePrincipal principal) {
        return ratings.myRating(principal, orderId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    /** Creates or replaces the customer's rating for a claimed order. */
    @PutMapping("/{orderId}/rating")
    public ShopRatingService.RatingView rateOrder(@PathVariable String orderId,
            @Valid @RequestBody ShopRatingService.RatingRequest request,
            @AuthenticationPrincipal FirebasePrincipal principal) {
        return ratings.rate(principal, orderId, request);
    }
}
