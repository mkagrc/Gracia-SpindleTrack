package com.example.spindletrack_android.data.api

import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/**
 * Attaches a fresh Firebase ID token to outgoing API requests when Authorization is not already set.
 */
class AuthTokenInterceptor(
    private val firebaseAuth: FirebaseAuth
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        if (original.header("Authorization") != null) {
            return chain.proceed(original)
        }

        val user = firebaseAuth.currentUser ?: return chain.proceed(original)
        val token = try {
            Tasks.await(user.getIdToken(false)).token
        } catch (ex: InterruptedException) {
            Thread.currentThread().interrupt()
            throw IOException("Interrupted while fetching Firebase ID token.", ex)
        } catch (ex: Exception) {
            throw IOException("Failed to fetch Firebase ID token.", ex)
        }

        if (token.isNullOrBlank()) {
            return chain.proceed(original)
        }

        val authenticated = original.newBuilder()
            .header("Authorization", "Bearer $token")
            .build()
        return chain.proceed(authenticated)
    }
}
