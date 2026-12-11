package com.example.spindletrack_android.auth

import com.example.spindletrack_android.data.api.AuthApi
import com.example.spindletrack_android.data.api.AuthSessionResponse
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.database.FirebaseDatabase
import kotlinx.coroutines.tasks.await
import retrofit2.HttpException

class AuthRepository(
    private val firebaseAuth: FirebaseAuth,
    private val authApi: AuthApi,
    @Suppress("unused") private val firebaseDatabase: FirebaseDatabase
) {
    fun hasSignedInUser(): Boolean = firebaseAuth.currentUser != null

    fun currentUserEmail(): String? = firebaseAuth.currentUser?.email

    suspend fun signIn(email: String, password: String): AuthSessionResponse {
        val result = firebaseAuth
            .signInWithEmailAndPassword(email.trim(), password)
            .await()
        val user = result.user
            ?: throw IllegalStateException("Firebase sign-in succeeded without a user.")
        return establishSession(user)
    }

    suspend fun restoreSession(): AuthSessionResponse? {
        val user = firebaseAuth.currentUser ?: return null
        return try {
            // Refresh Firebase user metadata so emailVerified reflects recent verification.
            user.reload().await()
            establishSession(user)
        } catch (error: EmailNotVerifiedException) {
            throw error
        } catch (error: HttpException) {
            if (error.code() == 401 || error.code() == 403) {
                firebaseAuth.signOut()
            }
            throw error
        }
    }

    fun signOut() {
        firebaseAuth.signOut()
    }

    private suspend fun establishSession(user: FirebaseUser): AuthSessionResponse {
        if (!user.isEmailVerified) {
            firebaseAuth.signOut()
            throw EmailNotVerifiedException()
        }

        // Force-refresh the ID token before calling POST /api/auth/session.
        val idToken = user.getIdToken(true).await().token
            ?: throw IllegalStateException("Could not obtain a Firebase ID token.")

        val session = authApi.createSession("Bearer $idToken")
        if (UserRole.fromApiValue(session.role) == null) {
            firebaseAuth.signOut()
            throw UnsupportedRoleException(session.role)
        }
        return session
    }
}
