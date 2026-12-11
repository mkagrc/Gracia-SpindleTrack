package com.spindletrack.common.controller;

import com.spindletrack.common.dto.AccountRequestCreateRequest;
import com.spindletrack.common.dto.AccountRequestView;
import com.spindletrack.common.service.AccountRequestService;
import com.spindletrack.security.FirebasePrincipal;

import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/me/account-requests")
public class MeAccountRequestController {
    private final AccountRequestService accountRequests;

    public MeAccountRequestController(AccountRequestService accountRequests) {
        this.accountRequests = accountRequests;
    }

    @GetMapping
    public AccountRequestView mine(@AuthenticationPrincipal FirebasePrincipal principal) {
        return accountRequests.mine(principal);
    }

    @PostMapping
    public AccountRequestView submit(@AuthenticationPrincipal FirebasePrincipal principal,
            @Valid @RequestBody AccountRequestCreateRequest request) {
        return accountRequests.submit(principal, request);
    }
}
