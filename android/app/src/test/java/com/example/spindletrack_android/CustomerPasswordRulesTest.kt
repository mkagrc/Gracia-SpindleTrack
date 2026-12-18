package com.example.spindletrack_android

import com.example.spindletrack_android.data.profile.CustomerPasswordRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomerPasswordRulesTest {

    @Test
    fun `password checks, passed count and strength mirror website`() {
        val empty = CustomerPasswordRules.passwordChecks("")
        assertEquals(listOf("length", "upper", "number", "symbol"), empty.map { it.key })
        assertTrue(empty.none { it.ok })
        assertEquals(0, CustomerPasswordRules.passedCount(""))
        assertEquals("Weak", CustomerPasswordRules.strength(""))

        assertEquals("Weak", CustomerPasswordRules.strength("abc"))
        assertEquals("Weak", CustomerPasswordRules.strength("abcdefgh"))
        assertEquals("Fair", CustomerPasswordRules.strength("Abcdefgh"))
        assertEquals("Fair", CustomerPasswordRules.strength("Abcdefg1"))
        assertTrue(CustomerPasswordRules.passwordChecks("Abcdefg1!").all { it.ok })
        assertEquals("Strong", CustomerPasswordRules.strength("Abcdefg1!"))
    }

    @Test
    fun `passwords match requires confirm entry and form validity mirrors website`() {
        assertFalse(CustomerPasswordRules.passwordsMatch("", ""))
        assertFalse(CustomerPasswordRules.passwordsMatch("Abcdefg1!", ""))
        assertFalse(CustomerPasswordRules.passwordsMatch("Abcdefg1!", "other"))
        assertTrue(CustomerPasswordRules.passwordsMatch("Abcdefg1!", "Abcdefg1!"))

        assertFalse(CustomerPasswordRules.isFormValid("", "Abcdefg1!", "Abcdefg1!"))
        assertFalse(CustomerPasswordRules.isFormValid("OldPass1!", "Abcdefg1", "Abcdefg1"))
        assertFalse(CustomerPasswordRules.isFormValid("OldPass1!", "Abcdefg1!", "different"))
        assertTrue(CustomerPasswordRules.isFormValid("OldPass1!", "Abcdefg1!", "Abcdefg1!"))
    }

    @Test
    fun `new password validation returns exact website messages`() {
        assertEquals(
            "Enter a new password.",
            CustomerPasswordRules.validateNewPassword("OldPass1!", "", "")
        )
        assertEquals(
            "Use at least 8 characters with one letter and one number.",
            CustomerPasswordRules.validateNewPassword("OldPass1!", "Ab1!", "Ab1!")
        )
        assertEquals(
            "Use at least 8 characters with one letter and one number.",
            CustomerPasswordRules.validateNewPassword("OldPass1!", "abcdefgh", "abcdefgh")
        )
        assertEquals(
            "Use at least 8 characters with one letter and one number.",
            CustomerPasswordRules.validateNewPassword("OldPass1!", "12345678", "12345678")
        )
        assertEquals(
            "Your new password must differ from your current password.",
            CustomerPasswordRules.validateNewPassword("Abcdefg1!", "Abcdefg1!", "Abcdefg1!")
        )
        assertEquals(
            "New passwords do not match.",
            CustomerPasswordRules.validateNewPassword("OldPass1!", "Abcdefg1!", "Abcdefg2!")
        )
        assertNull(
            CustomerPasswordRules.validateNewPassword("OldPass1!", "Abcdefg1!", "Abcdefg1!")
        )
    }

    @Test
    fun `submit validation requires current password and all strength checks`() {
        assertEquals(
            "Enter your current password.",
            CustomerPasswordRules.validateChangePasswordSubmit("", "Abcdefg1!", "Abcdefg1!")
        )
        assertEquals(
            "Meet every password requirement before continuing.",
            CustomerPasswordRules.validateChangePasswordSubmit("OldPass1!", "Password1", "Password1")
        )
        assertEquals(
            "New passwords do not match.",
            CustomerPasswordRules.validateChangePasswordSubmit("OldPass1!", "Abcdefg1!", "Abcdefg1?")
        )
        assertNull(
            CustomerPasswordRules.validateChangePasswordSubmit("OldPass1!", "Abcdefg1!", "Abcdefg1!")
        )
    }

    @Test
    fun `friendly password errors map Firebase codes like website`() {
        assertEquals(
            "Current password is incorrect.",
            CustomerPasswordRules.friendlyPasswordError("auth/wrong-password")
        )
        assertEquals(
            "Current password is incorrect.",
            CustomerPasswordRules.friendlyPasswordError("ERROR_INVALID_CREDENTIAL")
        )
        assertEquals(
            "Please sign in again, then retry.",
            CustomerPasswordRules.friendlyPasswordError("ERROR_REQUIRES_RECENT_LOGIN")
        )
        assertEquals(
            "Too many attempts. Try again later.",
            CustomerPasswordRules.friendlyPasswordError("auth/too-many-requests")
        )
        assertEquals(
            "A network error occurred. Check your connection and try again.",
            CustomerPasswordRules.friendlyPasswordError("auth/network-request-failed")
        )
        assertEquals(
            CustomerPasswordRules.DEFAULT_PASSWORD_ERROR,
            CustomerPasswordRules.friendlyPasswordError("auth/unknown")
        )
        assertEquals(
            CustomerPasswordRules.PASSWORD_EMAIL_FALLBACK,
            CustomerPasswordRules.friendlyPasswordError("auth/unknown", CustomerPasswordRules.PASSWORD_EMAIL_FALLBACK)
        )
        assertTrue(CustomerPasswordRules.shouldIgnoreResetError("auth/user-not-found"))
        assertFalse(CustomerPasswordRules.shouldIgnoreResetError("auth/network-request-failed"))
    }
}
