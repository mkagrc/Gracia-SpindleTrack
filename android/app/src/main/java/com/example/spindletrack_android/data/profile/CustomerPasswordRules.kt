package com.example.spindletrack_android.data.profile

object CustomerPasswordRules {
    const val PASSWORD_RESET_MESSAGE =
        "If an account exists for that email, we sent a password reset link. Check your inbox and Spam folder."
    const val GOOGLE_ONLY_PASSWORD_MESSAGE =
        "Your account uses Google sign-in, so there is no password to change here."
    const val PASSWORD_UPDATED_MESSAGE = "Your password was updated."
    const val DEFAULT_PASSWORD_ERROR = "The password action could not be completed. Please try again."
    const val PASSWORD_EMAIL_FALLBACK = "The password email could not be sent."
    const val CURRENT_PASSWORD_INCORRECT = "Current password is incorrect."
    const val RECENT_LOGIN_ERROR = "Please sign in again, then retry."
    const val TOO_MANY_ATTEMPTS_ERROR = "Too many attempts. Try again later."
    const val NETWORK_ERROR = "A network error occurred. Check your connection and try again."
    const val NO_EMAIL_ERROR = "No email address is available for this account."
    const val CURRENT_PASSWORD_REQUIRED = "Enter your current password."
    const val NEW_PASSWORD_REQUIRED = "Enter a new password."
    const val NEW_PASSWORD_WEAK = "Use at least 8 characters with one letter and one number."
    const val NEW_PASSWORD_SAME = "Your new password must differ from your current password."
    const val NEW_PASSWORD_MISMATCH = "New passwords do not match."
    const val MEET_REQUIREMENTS = "Meet every password requirement before continuing."

    data class PasswordCheck(val key: String, val label: String, val ok: Boolean)

    fun passwordChecks(value: String): List<PasswordCheck> = listOf(
        PasswordCheck("length", "At least 8 characters", value.length >= 8),
        PasswordCheck("upper", "One uppercase letter", value.any { it.isUpperCase() }),
        PasswordCheck("number", "One number", value.any { it.isDigit() }),
        PasswordCheck("symbol", "One symbol", value.any { !it.isLetterOrDigit() })
    )

    fun passedCount(value: String): Int = passwordChecks(value).count { it.ok }

    fun strength(value: String): String {
        val passed = passedCount(value)
        return when {
            passed <= 1 -> "Weak"
            passed < 4 -> "Fair"
            else -> "Strong"
        }
    }

    fun passwordsMatch(next: String, confirm: String): Boolean =
        confirm.isNotEmpty() && next == confirm

    fun isFormValid(current: String, next: String, confirm: String): Boolean =
        current.isNotEmpty() && passedCount(next) == 4 && passwordsMatch(next, confirm)

    fun validateNewPassword(
        currentPassword: String,
        newPassword: String,
        confirmPassword: String
    ): String? {
        if (newPassword.isEmpty()) return NEW_PASSWORD_REQUIRED
        if (newPassword.length < 8 || newPassword.none { it.isLetter() } || newPassword.none { it.isDigit() }) {
            return NEW_PASSWORD_WEAK
        }
        if (newPassword == currentPassword) return NEW_PASSWORD_SAME
        if (newPassword != confirmPassword) return NEW_PASSWORD_MISMATCH
        return null
    }

    fun validateChangePasswordSubmit(
        currentPassword: String,
        newPassword: String,
        confirmPassword: String
    ): String? {
        if (currentPassword.isEmpty()) return CURRENT_PASSWORD_REQUIRED
        validateNewPassword(currentPassword, newPassword, confirmPassword)?.let { return it }
        if (passedCount(newPassword) != 4) return MEET_REQUIREMENTS
        return null
    }

    fun friendlyPasswordError(errorCode: String?, fallback: String = DEFAULT_PASSWORD_ERROR): String {
        val code = errorCode.orEmpty().lowercase().replace('_', '-')
        return when {
            "wrong-password" in code || "invalid-credential" in code -> CURRENT_PASSWORD_INCORRECT
            "requires-recent-login" in code -> RECENT_LOGIN_ERROR
            "too-many-requests" in code -> TOO_MANY_ATTEMPTS_ERROR
            "network-request-failed" in code -> NETWORK_ERROR
            else -> fallback
        }
    }

    fun friendlyPasswordError(error: Throwable, fallback: String = DEFAULT_PASSWORD_ERROR): String {
        val code = (error as? com.google.firebase.auth.FirebaseAuthException)?.errorCode
            ?: error.message
        return friendlyPasswordError(code, fallback)
    }

    fun shouldIgnoreResetError(errorCode: String?): Boolean =
        errorCode.orEmpty().lowercase().contains("user-not-found")
}
