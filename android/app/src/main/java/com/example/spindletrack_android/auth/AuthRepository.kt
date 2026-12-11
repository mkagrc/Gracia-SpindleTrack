package com.example.spindletrack_android.auth

import com.example.spindletrack_android.data.api.AuthApi
import com.example.spindletrack_android.data.api.AuthSessionResponse
import com.example.spindletrack_android.data.api.ProfileApi
import com.example.spindletrack_android.data.api.ProfileResponse
import com.example.spindletrack_android.data.profile.PendingProfileApplier
import com.example.spindletrack_android.data.profile.PendingProfileDraft
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.userProfileChangeRequest
import com.google.firebase.database.FirebaseDatabase
import kotlinx.coroutines.tasks.await
import retrofit2.HttpException

class AuthRepository(
    private val firebaseAuth: FirebaseAuth,
    private val authApi: AuthApi,
    private val profileApi: ProfileApi,
    private val pendingProfileApplier: PendingProfileApplier,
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

    suspend fun createAccount(
        email: String,
        password: String,
        draft: PendingProfileDraft
    ) {
        val result = firebaseAuth
            .createUserWithEmailAndPassword(email.trim(), password)
            .await()
        val user = result.user
            ?: throw IllegalStateException("Firebase account creation succeeded without a user.")
        try {
            pendingProfileApplier.saveDraft(user.uid, draft)
            runCatching {
                user.updateProfile(userProfileChangeRequest { displayName = draft.fullName }).await()
            }
            user.sendEmailVerification().await()
        } finally {
            firebaseAuth.signOut()
        }
    }

    /**
     * Signs in temporarily to reload and resend the verification email, then signs out.
     * Returns true if the account is already verified, false if a new verification email was sent.
     */
    suspend fun resendVerificationEmail(email: String, password: String): Boolean {
        val result = firebaseAuth
            .signInWithEmailAndPassword(email.trim(), password)
            .await()
        val user = result.user
            ?: throw IllegalStateException("Firebase sign-in succeeded without a user.")
        try {
            user.reload().await()
            if (user.isEmailVerified) {
                return true
            }
            user.sendEmailVerification().await()
            return false
        } finally {
            firebaseAuth.signOut()
        }
    }

    suspend fun sendPasswordReset(email: String) {
        try {
            firebaseAuth.sendPasswordResetEmail(email.trim()).await()
        } catch (_: FirebaseAuthInvalidUserException) {
            // Treat unknown emails identically to avoid disclosing account existence.
        }
    }

    suspend fun getProfile(): ProfileResponse = profileApi.getProfile()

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

    fun signOut(clearDrafts: Boolean = true) {
        firebaseAuth.signOut()
        if (clearDrafts) {
            pendingProfileApplier.clearAll()
        }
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

        val savedProfile = pendingProfileApplier.applyIfPresent(user.uid)
        return if (savedProfile != null) {
            session.copy(
                fullName = savedProfile.fullName.ifBlank { session.fullName },
                latitude = savedProfile.latitude ?: session.latitude,
                longitude = savedProfile.longitude ?: session.longitude
            )
        } else {
            session
        }
    }
}
