package com.example.spindletrack_android.auth

import kotlin.math.ceil

/**
 * Normalizes Philippine mobile numbers to the local 11-digit form (09XXXXXXXXX).
 * Mirrors frontend philippineMobile.js and backend PhilippineMobile.java.
 */
object PhilippineMobile {
    const val ERROR_MESSAGE = "Enter a valid Philippine mobile number (e.g. 09171234567)."
    private val NON_DIGITS = Regex("\\D")
    private val PH_MOBILE_REGEX = Regex("^09\\d{9}$")

    fun normalize(value: String?): String? {
        var digits = value.orEmpty().replace(NON_DIGITS, "")
        if (digits.startsWith("63") && digits.length == 12) {
            digits = digits.substring(2)
        } else if (digits.startsWith("63") && digits.length == 11) {
            digits = "0${digits.substring(2)}"
        }
        if (!digits.startsWith("0") && digits.length == 10) {
            digits = "0$digits"
        }
        return if (PH_MOBILE_REGEX.matches(digits)) digits else null
    }

    fun isValid(value: String?): Boolean = normalize(value) != null
}

object AuthValidation {
    const val MAX_FULL_NAME_LENGTH = 160
    const val MAX_ADDRESS_LENGTH = 500
    const val MIN_PASSWORD_LENGTH = 6

    private val EMAIL_REGEX = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

    fun validateFullName(fullName: String?): String? {
        val trimmed = fullName.orEmpty().trim()
        if (trimmed.isEmpty()) return "Full name is required."
        if (trimmed.length > MAX_FULL_NAME_LENGTH) {
            return "Full name must be $MAX_FULL_NAME_LENGTH characters or fewer."
        }
        return null
    }

    fun validateMobile(mobile: String?, required: Boolean = true): String? {
        val trimmed = mobile.orEmpty().trim()
        if (trimmed.isEmpty()) {
            return if (required) "Mobile number is required." else null
        }
        return if (PhilippineMobile.normalize(trimmed) == null) {
            PhilippineMobile.ERROR_MESSAGE
        } else {
            null
        }
    }

    fun validateAddressPart(value: String?, fieldLabel: String): String? {
        return if (value.orEmpty().trim().isEmpty()) {
            "$fieldLabel is required."
        } else {
            null
        }
    }

    fun composeAddress(street: String, municipality: String, province: String): String {
        return listOf(street, municipality, province)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(", ")
    }

    fun validateComposedAddress(address: String): String? {
        val trimmed = address.trim()
        if (trimmed.isEmpty()) return "Address is required."
        if (trimmed.length > MAX_ADDRESS_LENGTH) {
            return "Address must be $MAX_ADDRESS_LENGTH characters or fewer."
        }
        return null
    }

    fun validateEmail(email: String?): String? {
        val trimmed = email.orEmpty().trim()
        if (trimmed.isEmpty()) return "Enter your email address."
        if (!EMAIL_REGEX.matches(trimmed)) return "Enter a valid email address."
        return null
    }

    fun validateSignInPassword(password: String?): String? {
        return if (password.isNullOrBlank()) "Enter your password." else null
    }

    fun validateNewPassword(password: String?): String? {
        if (password.isNullOrEmpty()) return "Enter a password."
        if (password.length < MIN_PASSWORD_LENGTH) {
            return "Use a password with at least $MIN_PASSWORD_LENGTH characters."
        }
        return null
    }

    fun validateConfirmPassword(password: String?, confirmPassword: String?): String? {
        if (confirmPassword.isNullOrEmpty()) return "Confirm your password."
        if (password != confirmPassword) return "Passwords do not match."
        return null
    }
}

object CooldownCalculator {
    const val DEFAULT_COOLDOWN_SECONDS = 60

    fun remainingSeconds(cooldownUntilMs: Long, nowMs: Long): Int {
        if (cooldownUntilMs <= nowMs) return 0
        return ceil((cooldownUntilMs - nowMs) / 1000.0).toInt()
    }

    fun nextCooldownUntilMs(nowMs: Long, cooldownSeconds: Int = DEFAULT_COOLDOWN_SECONDS): Long {
        return nowMs + cooldownSeconds * 1000L
    }
}
