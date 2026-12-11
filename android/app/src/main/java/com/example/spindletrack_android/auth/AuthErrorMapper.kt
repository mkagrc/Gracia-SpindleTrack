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

object AuthErrorMapper {
    const val SESSION_EXPIRED_MESSAGE = "Your session expired. Please sign in again."

    fun isUnauthorized(error: Throwable): Boolean =
        error is HttpException && error.code() == 401

    fun toUserMessage(error: Throwable): String {
        return when (error) {
            is EmailNotVerifiedException ->
                error.message ?: "Please verify your email first."

            is UnsupportedRoleException ->
                error.message ?: "Your account role is not supported on mobile."

            is FirebaseAuthUserCollisionException ->
                "An account already uses this email. Sign in instead."

            is FirebaseAuthWeakPasswordException ->
                "Use a password with at least 6 characters."

            is FirebaseAuthInvalidCredentialsException -> {
                if (error.errorCode == "ERROR_INVALID_EMAIL") {
                    "Enter a valid email address."
                } else {
                    "Incorrect email or password."
                }
            }

            is FirebaseAuthInvalidUserException ->
                "Incorrect email or password."

            is FirebaseTooManyRequestsException ->
                "Too many attempts. Please wait a moment and try again."

            is FirebaseNetworkException ->
                "Network error. Check your internet connection and try again."

            is FirebaseAuthException ->
                if (error.errorCode == "ERROR_INVALID_EMAIL") {
                    "Enter a valid email address."
                } else {
                    "Authentication failed. Please verify your details and try again."
                }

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

    private fun mapHttpException(error: HttpException): String {
        val rawBody = runCatching { error.response()?.errorBody()?.string() }.getOrNull()
        val backendMessage = SessionJson.parseErrorMessage(rawBody)

        return when (error.code()) {
            401 -> SESSION_EXPIRED_MESSAGE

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
