package com.spindletrack.common.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;

import org.junit.jupiter.api.Test;

class PhilippineMobileTest {

    @Test
    void acceptsLocalElevenDigitForm() {
        assertEquals(Optional.of("09171234567"), PhilippineMobile.normalize("09171234567"));
    }

    @Test
    void stripsSeparators() {
        assertEquals(Optional.of("09171234567"), PhilippineMobile.normalize("0917-123-4567"));
        assertEquals(Optional.of("09171234567"), PhilippineMobile.normalize(" 0917 123 4567 "));
    }

    @Test
    void convertsCountryCodePrefix() {
        assertEquals(Optional.of("09171234567"), PhilippineMobile.normalize("+639171234567"));
        assertEquals(Optional.of("09171234567"), PhilippineMobile.normalize("639171234567"));
        assertEquals(Optional.of("09171234567"), PhilippineMobile.normalize("63 917 123 4567"));
    }

    @Test
    void convertsBareTenDigitForm() {
        assertEquals(Optional.of("09171234567"), PhilippineMobile.normalize("9171234567"));
    }

    @Test
    void rejectsInvalidNumbers() {
        assertTrue(PhilippineMobile.normalize(null).isEmpty());
        assertTrue(PhilippineMobile.normalize("").isEmpty());
        assertTrue(PhilippineMobile.normalize("12345").isEmpty());
        assertTrue(PhilippineMobile.normalize("0917123456").isEmpty());
        assertTrue(PhilippineMobile.normalize("091712345678").isEmpty());
        assertTrue(PhilippineMobile.normalize("0212345678").isEmpty());
    }
}
