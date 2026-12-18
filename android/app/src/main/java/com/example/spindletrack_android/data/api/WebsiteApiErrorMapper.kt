package com.example.spindletrack_android.data.api

import com.example.spindletrack_android.auth.AuthErrorMapper
import retrofit2.HttpException

/**
 * Mirrors frontend/src/shared/services/api.js apiErrorMessage(). 401 is still
 * surfaced as a sign-out trigger by callers via AuthErrorMapper.isUnauthorized.
 */
object WebsiteApiErrorMapper {
    const val DEFAULT_ACTION_ERROR = "The request could not be completed. Please try again."
    const val SIGN_IN_REQUIRED = "Your sign-in session has expired or is invalid. Sign in again to continue."
    const val FORBIDDEN_FALLBACK = "You do not have permission to do this, or your shop is not active."
    const val CONFLICT_FALLBACK = "The shop status changed before this action completed. Refresh and try again."
    const val SHOP_NOT_ACTIVE_FALLBACK = "This shop is not active yet. Shop operations are currently blocked."

    fun serverErrorMessage(
        status: Int?,
        backendMessage: String?,
        code: String?,
        fallback: String = DEFAULT_ACTION_ERROR
    ): String {
        val message = backendMessage?.takeIf { it.isNotBlank() }.orEmpty()
        if (code == "SHOP_NOT_ACTIVE") {
            return message.ifEmpty { SHOP_NOT_ACTIVE_FALLBACK }
        }
        return when (status) {
            401 -> SIGN_IN_REQUIRED
            403 -> message.ifEmpty { FORBIDDEN_FALLBACK }
            409 -> message.ifEmpty { CONFLICT_FALLBACK }
            else -> message.ifEmpty { fallback }
        }
    }

    fun message(error: Throwable, fallback: String = DEFAULT_ACTION_ERROR): String {
        if (error is HttpException) {
            val parsed = parseErrorBody(error)
            return serverErrorMessage(error.code(), parsed?.message, parsed?.code, fallback)
        }
        return AuthErrorMapper.toUserMessage(error)
    }

    private fun parseErrorBody(error: HttpException): ApiErrorResponse? {
        val raw = runCatching { error.response()?.errorBody()?.string() }.getOrNull()
        if (raw.isNullOrBlank()) return null
        return runCatching {
            SessionJson.json.decodeFromString(ApiErrorResponse.serializer(), raw)
        }.getOrNull()
    }
}
