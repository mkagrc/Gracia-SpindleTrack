package com.example.spindletrack_android.auth

import com.example.spindletrack_android.data.api.SessionJson
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import retrofit2.HttpException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class EmailNotVerifiedException :
    Exception("Please verify your email first.")

class UnsupportedRoleException(role: String?) :
    Exception("Your account role (${role ?: "unknown"}) is not supported on mobile.")

enum class FirebaseErrorKind {
    USER_COLLISION,
    WEAK_PASSWORD,
    INVALID_CREDENTIALS,
    INVALID_USER,
    TOO_MANY_REQUESTS,
    NETWORK,
    OTHER
}

object AuthErrorMapper {
    const val SESSION_EXPIRED_MESSAGE = "Your session expired. Please sign in again."
    const val INCORRECT_CREDENTIALS_MESSAGE = "Incorrect email or password."

    fun isUnauthorized(error: Throwable): Boolean =
        error is HttpException && error.code() == 401

    fun toUserMessage(error: Throwable): String {
        return when (error) {
            is EmailNotVerifiedException ->
                error.message ?: "Please verify your email first."

            is UnsupportedRoleException ->
                error.message ?: "Your account role is not supported on mobile."

            is FirebaseAuthUserCollisionException ->
                mapFirebaseError(error.errorCode, FirebaseErrorKind.USER_COLLISION)

            is FirebaseAuthWeakPasswordException ->
                mapFirebaseError(error.errorCode, FirebaseErrorKind.WEAK_PASSWORD)

            is FirebaseAuthInvalidCredentialsException ->
                mapFirebaseError(error.errorCode, FirebaseErrorKind.INVALID_CREDENTIALS)

            is FirebaseAuthInvalidUserException ->
                mapFirebaseError(error.errorCode, FirebaseErrorKind.INVALID_USER)

            is FirebaseTooManyRequestsException ->
                mapFirebaseError(null, FirebaseErrorKind.TOO_MANY_REQUESTS)

            is FirebaseNetworkException ->
                mapFirebaseError(null, FirebaseErrorKind.NETWORK)

            is FirebaseAuthException ->
                mapFirebaseError(error.errorCode, FirebaseErrorKind.OTHER)

            is HttpException -> mapHttpException(error)

            is ConnectException,
            is SocketTimeoutException ->
                "Cannot reach the SpindleTrack server. Make sure the backend is running and try again."

            is UnknownHostException ->
                "Network error. Check your connection and server address."

            is IOException ->
                "Unable to connect to the SpindleTrack server. Check your connection and try again."

            else -> error.message?.takeIf { it.isNotBlank() }
                ?: "Something went wrong. Please try again."
        }
    }

    fun mapFirebaseError(errorCode: String?, kind: FirebaseErrorKind): String {
        return when (kind) {
            FirebaseErrorKind.USER_COLLISION ->
                "An account already uses this email. Sign in instead."

            FirebaseErrorKind.WEAK_PASSWORD ->
                "Use a password with at least 6 characters."

            FirebaseErrorKind.INVALID_CREDENTIALS -> {
                if (errorCode == "ERROR_INVALID_EMAIL") {
                    "Enter a valid email address."
                } else {
                    INCORRECT_CREDENTIALS_MESSAGE
                }
            }

            FirebaseErrorKind.INVALID_USER -> when (errorCode) {
                "ERROR_USER_DISABLED" -> "This account has been disabled."
                "ERROR_USER_TOKEN_EXPIRED",
                "ERROR_INVALID_USER_TOKEN" -> SESSION_EXPIRED_MESSAGE
                else -> INCORRECT_CREDENTIALS_MESSAGE
            }

            FirebaseErrorKind.TOO_MANY_REQUESTS ->
                "Too many attempts. Please wait a moment and try again."

            FirebaseErrorKind.NETWORK ->
                "Network error. Check your internet connection and try again."

            FirebaseErrorKind.OTHER -> when (errorCode) {
                "ERROR_INVALID_EMAIL" -> "Enter a valid email address."
                "ERROR_USER_DISABLED" -> "This account has been disabled."
                "ERROR_USER_TOKEN_EXPIRED",
                "ERROR_INVALID_USER_TOKEN" -> SESSION_EXPIRED_MESSAGE
                else -> "Authentication failed. Please try again."
            }
        }
    }

    private fun mapHttpException(error: HttpException): String {
        val rawBody = runCatching { error.response()?.errorBody()?.string() }.getOrNull()
        val backendMessage = SessionJson.parseErrorMessage(rawBody)

        return when (error.code()) {
            401 -> backendMessage ?: SESSION_EXPIRED_MESSAGE

            403 -> backendMessage
                ?: "You do not have permission to sign in with this account."

            409 -> backendMessage
                ?: "This account cannot be used here. Please try another account."

            in 500..599 -> backendMessage
                ?: "The SpindleTrack server is temporarily unavailable. Please try again."

            else -> backendMessage
                ?: "Server returned an unexpected error (${error.code()})."
        }
    }
}
