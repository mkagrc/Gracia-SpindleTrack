package com.spindletrack.admin.controller;

import com.spindletrack.common.dto.AccountRequestDecisionRequest;
import com.spindletrack.common.dto.AccountRequestView;
import com.spindletrack.common.service.AccountRequestService;
import com.spindletrack.security.FirebasePrincipal;

import java.util.List;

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
@RequestMapping("/api/admin/account-requests")
@PreAuthorize("hasRole('PLATFORM_ADMIN')")
public class AdminAccountRequestController {
    private final AccountRequestService accountRequests;

    public AdminAccountRequestController(AccountRequestService accountRequests) {
        this.accountRequests = accountRequests;
    }

    @GetMapping
    public List<AccountRequestView> pending(@AuthenticationPrincipal FirebasePrincipal admin) {
        return accountRequests.pending(admin);
    }

    @PostMapping("/{userId}/approve")
    public AccountRequestView approve(@PathVariable String userId,
            @AuthenticationPrincipal FirebasePrincipal admin) {
        return accountRequests.approve(userId, admin);
    }

    @PostMapping("/{userId}/reject")
    public AccountRequestView reject(@PathVariable String userId,
            @Valid @RequestBody(required = false) AccountRequestDecisionRequest request,
            @AuthenticationPrincipal FirebasePrincipal admin) {
        return accountRequests.reject(userId, admin, request == null ? null : request.reason());
    }
}
