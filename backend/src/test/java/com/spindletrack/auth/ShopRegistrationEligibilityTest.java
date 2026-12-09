package com.spindletrack.auth;

import com.spindletrack.welcome.service.ShopRegistrationEligibility;

import com.spindletrack.common.model.UserAccount;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class ShopRegistrationEligibilityTest {
    private final ShopRegistrationEligibility eligibility = new ShopRegistrationEligibility();

    @Test
    void unassociatedCustomerCanRegister() {
        assertDoesNotThrow(() -> eligibility.requireEligible(account("CUSTOMER", null, null)));
    }

    @Test
    void customerWithAnOpenApplicationCannotRegisterASecondShop() {
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> eligibility.requireEligible(account("CUSTOMER", null, "shop-pending")));
        assertEquals("Please use another account.", exception.getReason());
    }

    @Test
    void ownerStaffAndPlatformAdminCannotRegisterAnotherShop() {
        for (String role : new String[] {"OWNER", "STAFF", "PLATFORM_ADMIN"}) {
            ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                    () -> eligibility.requireEligible(account(role, "shop-1", null)));
            assertEquals("Please use another account.", exception.getReason());
        }
    }

    @Test
    void customerAlreadyAssociatedWithAShopCannotRegisterAnotherShop() {
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> eligibility.requireEligible(account("CUSTOMER", "shop-1", null)));
        assertEquals("Please use another account.", exception.getReason());
    }

    private static UserAccount account(String role, String shopId, String pendingShopId) {
        return new UserAccount("user-1", "firebase-uid", "Test User", "test@example.com", role, true, shopId,
                null, null, null, null, pendingShopId);
    }
}
