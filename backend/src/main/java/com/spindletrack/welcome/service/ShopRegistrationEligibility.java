package com.spindletrack.welcome.service;

import com.spindletrack.common.model.UserAccount;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class ShopRegistrationEligibility {
    public void requireEligible(UserAccount account) {
        if (!"CUSTOMER".equals(account.role()) || account.shopId() != null || account.pendingShopId() != null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Please use another account.");
        }
    }
}
