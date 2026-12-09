package com.spindletrack.owner.controller;

import com.spindletrack.owner.service.OwnerOperationsService;

import com.spindletrack.security.FirebasePrincipal;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.RequestParam;

@RestController
@RequestMapping("/api/shops/mine")
public class OwnerOperationsController {
    private final OwnerOperationsService operations;
    public OwnerOperationsController(OwnerOperationsService operations) { this.operations = operations; }

    @GetMapping("/unclaimed")
    @PreAuthorize("hasAnyRole('OWNER','STAFF')")
    public List<OwnerOperationsService.UnclaimedOrder> unclaimed(@AuthenticationPrincipal FirebasePrincipal principal) {
        return operations.unclaimed(principal);
    }

    @GetMapping("/ready-orders")
    @PreAuthorize("hasAnyRole('OWNER','STAFF')")
    public OwnerOperationsService.ReadyAndClaimedResult readyOrders(@AuthenticationPrincipal FirebasePrincipal principal) {
        return operations.readyOrders(principal);
    }

        @GetMapping("/reports")
    @PreAuthorize("hasRole('OWNER')")
    public OwnerOperationsService.OwnerReport reports(@AuthenticationPrincipal FirebasePrincipal principal,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) String timezone) {
        return operations.report(principal, from, to, year, timezone);
    }
}
