package com.example.spindletrack_android.data.api

import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong

/**
 * Attaches a fresh Firebase ID token to authenticated outgoing API requests when Authorization is
 * not already set. Public endpoints under /api/public/ are always sent without an auth header.
 */
class AuthTokenInterceptor(
    private val firebaseAuth: FirebaseAuth
) : Interceptor {

    private val authGeneration = AtomicLong(0L)

    fun reset() {
        authGeneration.incrementAndGet()
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        if (original.url.encodedPath.startsWith("/api/public/")) {
            return chain.proceed(original)
        }
        if (original.header("Authorization") != null) {
            return chain.proceed(original)
        }

        val generationAtStart = authGeneration.get()
        val user = firebaseAuth.currentUser ?: return chain.proceed(original)
        val token = try {
            Tasks.await(user.getIdToken(false)).token
        } catch (ex: InterruptedException) {
            Thread.currentThread().interrupt()
            throw IOException("Interrupted while fetching Firebase ID token.", ex)
        } catch (ex: Exception) {
            if (firebaseAuth.currentUser == null || authGeneration.get() != generationAtStart) {
                return chain.proceed(original)
            }
            throw IOException("Failed to fetch Firebase ID token.", ex)
        }

        if (token.isNullOrBlank() || authGeneration.get() != generationAtStart) {
            return chain.proceed(original)
        }

        val authenticated = original.newBuilder()
            .header("Authorization", "Bearer $token")
            .build()
        return chain.proceed(authenticated)
    }
}
