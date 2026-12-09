package com.spindletrack.auth;

import com.spindletrack.welcome.service.ShopRegistrationService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

class ShopRegistrationKeyTest {
    @Test
    void registrationKeyIgnoresCasePunctuationAndSpacing() {
        assertEquals(ShopRegistrationService.registrationKey("Fresh Fold Laundry", "12 Rizal St., Lucena"),
                ShopRegistrationService.registrationKey("  fresh fold   laundry ", "12 RIZAL ST LUCENA"));
    }

    @Test
    void registrationKeyChangesWhenAddressOrNameChanges() {
        assertNotEquals(ShopRegistrationService.registrationKey("Fresh Fold", "12 Rizal St."),
                ShopRegistrationService.registrationKey("Fresh Fold", "14 Rizal St."));
        assertNotEquals(ShopRegistrationService.registrationKey("Fresh Fold", "12 Rizal St."),
                ShopRegistrationService.registrationKey("Fresh Fold Laundry", "12 Rizal St."));
    }
}
