package com.spindletrack.welcome.controller;

import com.spindletrack.welcome.service.PublicClientAddressResolver;
import com.spindletrack.welcome.service.PublicOrderLookupService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/public/orders")
public class PublicOrderLookupController {
    private final PublicOrderLookupService lookups;
    private final PublicClientAddressResolver clientAddresses;

    public PublicOrderLookupController(PublicOrderLookupService lookups, PublicClientAddressResolver clientAddresses) {
        this.lookups = lookups;
        this.clientAddresses = clientAddresses;
    }

    @GetMapping("/lookup")
    public PublicOrderLookupService.WalkInOrder lookup(
            @RequestParam(required = false) String orderCode,
            @RequestParam(required = false) String mobile,
            HttpServletRequest request) {
        return lookups.lookup(orderCode, mobile, clientAddresses.resolve(request));
    }

    @PostMapping("/invoice")
    public PublicOrderLookupService.PublicInvoice invoice(
            @RequestBody(required = false) PublicOrderLookupService.InvoiceRequest body,
            HttpServletRequest request,
            HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return lookups.invoice(body, clientAddresses.resolve(request));
    }

    @PostMapping("/paypal-order")
    public PublicOrderLookupService.PublicPayPalOrderResponse createPayPalOrder(
            @RequestBody(required = false) PublicOrderLookupService.PublicPayPalOrderRequest body,
            HttpServletRequest request) {
        return lookups.createPublicPayPalOrder(body, clientAddresses.resolve(request));
    }

    @PostMapping("/paypal-capture")
    public PublicOrderLookupService.PublicPayPalCaptureResponse capturePayPalOrder(
            @RequestBody(required = false) PublicOrderLookupService.PublicPayPalCaptureRequest body,
            HttpServletRequest request) {
        return lookups.capturePublicPayPalOrder(body, clientAddresses.resolve(request));
    }
}
