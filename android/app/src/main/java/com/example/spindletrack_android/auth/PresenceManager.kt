package com.example.spindletrack_android.auth

import android.util.Log
import com.example.spindletrack_android.data.api.AuthSessionResponse
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.OnDisconnect
import com.google.firebase.database.ServerValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.util.concurrent.atomic.AtomicBoolean

object PresenceConfig {
    fun groupForRole(role: UserRole): String = when (role) {
        UserRole.CUSTOMER -> "customers"
        UserRole.STAFF -> "staff"
        UserRole.OWNER -> "owners"
        UserRole.PLATFORM_ADMIN -> "admin"
    }

    fun buildPayload(
        online: Boolean,
        role: UserRole,
        shopId: String?,
        timestampValue: Any = ServerValue.TIMESTAMP
    ): Map<String, Any> {
        val payload = linkedMapOf<String, Any>(
            "online" to online,
            "lastSeen" to timestampValue
        )
        if (role == UserRole.STAFF && !shopId.isNullOrBlank()) {
            payload["shopId"] = shopId
        }
        return payload
    }
}

class PresenceManager(
    private val firebaseAuth: FirebaseAuth,
    private val firebaseDatabase: FirebaseDatabase
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val loggedFailure = AtomicBoolean(false)

    private var activeRef: DatabaseReference? = null
    private var activeDisconnect: OnDisconnect? = null
    private var activeRole: UserRole? = null
    private var activeShopId: String? = null
    private var desiredSession: Pair<AuthSessionResponse, UserRole>? = null
    private var isForeground: Boolean = true

    fun onForegroundChanged(foreground: Boolean) {
        isForeground = foreground
        scope.launch {
            if (foreground) {
                val current = desiredSession ?: return@launch
                startInternal(current.first, current.second)
            } else {
                stopInternal(clearDesiredSession = false)
            }
        }
    }

    fun startForSession(session: AuthSessionResponse, role: UserRole) {
        desiredSession = session to role
        if (!isForeground) return
        scope.launch {
            startInternal(session, role)
        }
    }

    suspend fun stop() {
        stopInternal(clearDesiredSession = true)
    }

    private suspend fun startInternal(session: AuthSessionResponse, role: UserRole) {
        mutex.withLock {
            val user = firebaseAuth.currentUser ?: return
            stopLocked(clearDesiredSession = false)

            val group = PresenceConfig.groupForRole(role)
            val shopId = session.shopId ?: session.shop?.id
            if (role == UserRole.STAFF && shopId.isNullOrBlank()) {
                logOnce("Skipping staff presence write because shopId is missing.")
                return
            }

            try {
                // Ensure RTDB sees freshly minted custom claims (role, shopId) after /api/auth/session.
                user.getIdToken(true).await()
                val ref = firebaseDatabase.getReference("presence").child(group).child(user.uid)
                val offlinePayload = PresenceConfig.buildPayload(
                    online = false,
                    role = role,
                    shopId = shopId
                )
                val onlinePayload = PresenceConfig.buildPayload(
                    online = true,
                    role = role,
                    shopId = shopId
                )

                val disconnect = ref.onDisconnect()
                disconnect.setValue(offlinePayload).await()
                ref.setValue(onlinePayload).await()

                activeRef = ref
                activeDisconnect = disconnect
                activeRole = role
                activeShopId = shopId
            } catch (ce: CancellationException) {
                throw ce
            } catch (error: Throwable) {
                logOnce("Presence write failed (${error::class.java.simpleName}): ${error.message}")
            }
        }
    }

    private suspend fun stopInternal(clearDesiredSession: Boolean) {
        mutex.withLock {
            stopLocked(clearDesiredSession)
        }
    }

    private suspend fun stopLocked(clearDesiredSession: Boolean) {
        if (clearDesiredSession) {
            desiredSession = null
        }
        val ref = activeRef
        val disconnect = activeDisconnect
        val role = activeRole
        val shopId = activeShopId

        activeRef = null
        activeDisconnect = null
        activeRole = null
        activeShopId = null

        if (disconnect != null) {
            try {
                disconnect.cancel().await()
            } catch (ce: CancellationException) {
                throw ce
            } catch (error: Throwable) {
                logOnce("Presence onDisconnect cancel failed: ${error.message}")
            }
        }

        if (ref != null && role != null && firebaseAuth.currentUser != null) {
            try {
                val offlinePayload = PresenceConfig.buildPayload(
                    online = false,
                    role = role,
                    shopId = shopId
                )
                ref.setValue(offlinePayload).await()
            } catch (ce: CancellationException) {
                throw ce
            } catch (error: Throwable) {
                logOnce("Presence offline write failed: ${error.message}")
            }
        }
    }

    private fun logOnce(message: String) {
        if (loggedFailure.compareAndSet(false, true)) {
            Log.w(TAG, message)
        }
    }

    private companion object {
        const val TAG = "SpindlePresence"
    }
}
