package com.spindletrack.customer.controller;

import com.spindletrack.common.service.ShopOrderService;
import com.spindletrack.security.FirebasePrincipal;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/me/checkout-drafts")
@PreAuthorize("hasRole('CUSTOMER')")
public class CustomerCheckoutDraftController {
    private final ShopOrderService orders;

    public CustomerCheckoutDraftController(ShopOrderService orders) { this.orders = orders; }

    @GetMapping("/active")
    public ResponseEntity<ShopOrderService.CheckoutDraft> active(
            @AuthenticationPrincipal FirebasePrincipal principal) {
        ShopOrderService.CheckoutDraft draft = orders.getMyActiveCheckoutDraft(principal);
        return draft == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(draft);
    }

    @GetMapping("/{draftId}")
    public ShopOrderService.CheckoutDraft get(@PathVariable String draftId,
            @AuthenticationPrincipal FirebasePrincipal principal) {
        return orders.getMyCheckoutDraft(principal, draftId);
    }

    @PostMapping("/{draftId}/paypal-order")
    public ShopOrderService.CheckoutDraftPayPalResult createPayPalOrder(@PathVariable String draftId,
            @RequestBody(required = false) ShopOrderService.PayPalOrderRequest request,
            @AuthenticationPrincipal FirebasePrincipal principal) {
        return orders.createMyCheckoutDraftPayPalOrder(principal, draftId, request);
    }

    @PostMapping("/{draftId}/paypal-capture")
    public ShopOrderService.CheckoutDraft capturePayPalOrder(@PathVariable String draftId,
            @RequestBody(required = false) ShopOrderService.PayPalCaptureRequest request,
            @AuthenticationPrincipal FirebasePrincipal principal) {
        return orders.captureMyCheckoutDraftPayPalOrder(principal, draftId, request);
    }

    @PostMapping("/{draftId}/paypal-sync")
    public ShopOrderService.CheckoutDraftSyncResult syncPayPalPayment(@PathVariable String draftId,
            @AuthenticationPrincipal FirebasePrincipal principal) {
        return orders.syncMyCheckoutDraftPayPalPayment(principal, draftId);
    }

    @PostMapping("/{draftId}/decline")
    public ShopOrderService.CheckoutDraft decline(@PathVariable String draftId,
            @AuthenticationPrincipal FirebasePrincipal principal) {
        return orders.declineMyCheckoutDraft(principal, draftId);
    }
}
