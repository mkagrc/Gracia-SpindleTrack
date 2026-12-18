package com.example.spindletrack_android

import com.example.spindletrack_android.auth.AuthValidation
import com.example.spindletrack_android.auth.CooldownCalculator
import com.example.spindletrack_android.auth.PhilippineMobile
import com.example.spindletrack_android.ui.customer.CustomerProfileViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AuthValidationTest {

    @Test
    fun `full name validation enforces required and 160 char limit`() {
        assertEquals("Full name is required.", AuthValidation.validateFullName(null))
        assertEquals("Full name is required.", AuthValidation.validateFullName(""))
        assertEquals("Full name is required.", AuthValidation.validateFullName("   "))

        assertNull(AuthValidation.validateFullName("Maria Santos"))
        assertNull(AuthValidation.validateFullName("a".repeat(160)))

        assertEquals(
            "Full name must be 160 characters or fewer.",
            AuthValidation.validateFullName("a".repeat(161))
        )
        assertNull(AuthValidation.validateFullName("  " + "a".repeat(160) + "  "))
    }

    @Test
    fun `philippine mobile normalizes local, separator, country-code, and bare forms`() {
        assertEquals("09171234567", PhilippineMobile.normalize("09171234567"))
        assertEquals("09171234567", PhilippineMobile.normalize("0917-123-4567"))
        assertEquals("09171234567", PhilippineMobile.normalize("+63 917 123 4567"))
        assertEquals("09171234567", PhilippineMobile.normalize("639171234567"))
        assertEquals("09171234567", PhilippineMobile.normalize("9171234567"))
    }

    @Test
    fun `philippine mobile rejects invalid numbers`() {
        assertNull(PhilippineMobile.normalize(null))
        assertNull(PhilippineMobile.normalize(""))
        assertNull(PhilippineMobile.normalize("12345"))
        assertNull(PhilippineMobile.normalize("0212345678"))
        assertNull(PhilippineMobile.normalize("0917123456"))
        assertNull(PhilippineMobile.normalize("091712345678"))
        assertNull(PhilippineMobile.normalize("08171234567"))

        assertEquals("Mobile number is required.", AuthValidation.validateMobile("", required = true))
        assertNull(AuthValidation.validateMobile("", required = false))
        assertEquals(
            PhilippineMobile.ERROR_MESSAGE,
            AuthValidation.validateMobile("0212345678", required = true)
        )
        assertNull(AuthValidation.validateMobile("+63 917 123 4567", required = true))
    }

    @Test
    fun `password and confirm rules enforce min 6 characters and matching`() {
        assertEquals("Enter a password.", AuthValidation.validateNewPassword(""))
        assertEquals(
            "Use a password with at least 6 characters.",
            AuthValidation.validateNewPassword("12345")
        )
        assertNull(AuthValidation.validateNewPassword("123456"))

        assertEquals("Confirm your password.", AuthValidation.validateConfirmPassword("secret1", ""))
        assertEquals(
            "Passwords do not match.",
            AuthValidation.validateConfirmPassword("secret1", "secret2")
        )
        assertNull(AuthValidation.validateConfirmPassword("secret1", "secret1"))
    }

    @Test
    fun `cooldown calculator computes remaining seconds and rounds up partial seconds`() {
        val now = 1_000_000L
        assertEquals(0, CooldownCalculator.remainingSeconds(0L, now))
        assertEquals(0, CooldownCalculator.remainingSeconds(now, now))
        assertEquals(0, CooldownCalculator.remainingSeconds(now - 500L, now))
        assertEquals(1, CooldownCalculator.remainingSeconds(now + 1L, now))
        assertEquals(1, CooldownCalculator.remainingSeconds(now + 999L, now))
        assertEquals(60, CooldownCalculator.remainingSeconds(CooldownCalculator.nextCooldownUntilMs(now), now))
    }

    @Test
    fun `address composer joins non-blank segments and checks max length`() {
        val composed = AuthValidation.composeAddress(" 12 Mabini St ", " Consolacion ", " Cebu ")
        assertEquals("12 Mabini St, Consolacion, Cebu", composed)
        assertNull(AuthValidation.validateComposedAddress(composed))
        assertNotNull(AuthValidation.validateComposedAddress("x".repeat(501)))
    }

    @Test
    fun `initials helper matches expected avatar initials`() {
        assertEquals("MS", CustomerProfileViewModel.initialsFor("Maria Santos", "m@example.com"))
        assertEquals("MA", CustomerProfileViewModel.initialsFor("Maria", "m@example.com"))
        assertEquals("M@", CustomerProfileViewModel.initialsFor("", "m@example.com"))
    }
}
