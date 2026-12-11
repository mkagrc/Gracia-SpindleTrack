package com.spindletrack.common.controller;

import com.spindletrack.common.service.ShopOrderService;
import com.spindletrack.security.FirebasePrincipal;

import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/shops/checkout-drafts")
public class CheckoutDraftController {
    private final ShopOrderService orders;

    public CheckoutDraftController(ShopOrderService orders) { this.orders = orders; }

    @PostMapping
    @PreAuthorize("hasRole('STAFF')")
    public ShopOrderService.CheckoutDraft create(
            @Valid @RequestBody ShopOrderService.CreateOrderRequest request,
            @AuthenticationPrincipal FirebasePrincipal principal) {
        return orders.createCheckoutDraft(principal, request);
    }

    @GetMapping("/{draftId}")
    @PreAuthorize("hasRole('STAFF')")
    public ShopOrderService.CheckoutDraft get(@PathVariable String draftId,
            @AuthenticationPrincipal FirebasePrincipal principal) {
        return orders.getCheckoutDraft(principal, draftId);
    }

    @PostMapping("/{draftId}/cancel")
    @PreAuthorize("hasRole('STAFF')")
    public ShopOrderService.CheckoutDraft cancel(@PathVariable String draftId,
            @AuthenticationPrincipal FirebasePrincipal principal) {
        return orders.cancelCheckoutDraft(principal, draftId);
    }

    @PostMapping("/{draftId}/create-order")
    @PreAuthorize("hasRole('STAFF')")
    public ShopOrderService.OrderSummary createOrder(@PathVariable String draftId,
            @AuthenticationPrincipal FirebasePrincipal principal) {
        return orders.createOrderFromCheckoutDraft(principal, draftId);
    }
}
