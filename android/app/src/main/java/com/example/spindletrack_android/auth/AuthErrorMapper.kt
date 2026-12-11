package com.example.spindletrack_android.auth

import com.example.spindletrack_android.data.api.SessionJson
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import retrofit2.HttpException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class EmailNotVerifiedException :
    Exception("Please verify your email before signing in.")

class UnsupportedRoleException(role: String?) :
    Exception("Your account role (${role ?: "unknown"}) is not supported on mobile.")

object AuthErrorMapper {
    fun toUserMessage(error: Throwable): String {
        return when (error) {
            is EmailNotVerifiedException ->
                error.message ?: "Please verify your email before signing in."

            is UnsupportedRoleException ->
                error.message ?: "Your account role is not supported on mobile."

            is FirebaseAuthInvalidCredentialsException,
            is FirebaseAuthInvalidUserException ->
                "Incorrect email or password."

            is FirebaseTooManyRequestsException ->
                "Too many sign-in attempts. Please wait a moment and try again."

            is FirebaseNetworkException ->
                "Network error. Check your internet connection and try again."

            is FirebaseAuthException ->
                "Authentication failed. Please verify your credentials and try again."

            is HttpException -> mapHttpException(error)

            is ConnectException,
            is SocketTimeoutException ->
                "Cannot reach the SpindleTrack server. Make sure the backend is running and try again."

            is UnknownHostException ->
                "Network error. Check your connection and server address."

            is IOException ->
                "Unable to connect to the SpindleTrack server. Check your connection and try again."

            else -> error.message?.takeIf { it.isNotBlank() }
                ?: "Sign-in failed. Please try again."
        }
    }

    private fun mapHttpException(error: HttpException): String {
        val rawBody = runCatching { error.response()?.errorBody()?.string() }.getOrNull()
        val backendMessage = SessionJson.parseErrorMessage(rawBody)

        return when (error.code()) {
            401 -> backendMessage
                ?: "Your sign-in session is invalid or expired. Please sign in again."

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
