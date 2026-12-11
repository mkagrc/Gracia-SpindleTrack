package com.example.spindletrack_android.data.orders

import android.util.Log
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

data class OrderStatusSnapshot(
    val stage: String? = null,
    val status: String? = null
)

/**
 * Pure state machine tracking live RTDB stage and payment status changes per order.
 * - First snapshot seeds state without triggering a payment refresh.
 * - Stage changes invoke [onStageChange] immediately.
 * - Payment status changes are debounced by [paymentDebounceMs] (1000 ms default).
 */
class OrderStatusChangeTracker(
    private val scope: CoroutineScope,
    private val paymentDebounceMs: Long = DEFAULT_PAYMENT_DEBOUNCE_MS,
    private val onStageChange: (orderId: String, stage: String) -> Unit = { _, _ -> },
    private val onPaymentRefresh: (orderId: String) -> Unit = {}
) {
    private val seen = mutableMapOf<String, OrderStatusSnapshot>()
    private val paymentJobs = mutableMapOf<String, Job>()

    fun observe(orderId: String, stage: String?, status: String?) {
        val cleanStage = stage?.trim()?.takeIf { it.isNotEmpty() }
        val cleanStatus = status?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanStage == null && cleanStatus == null) return

        val previous = seen[orderId]
        val next = OrderStatusSnapshot(
            stage = cleanStage ?: previous?.stage,
            status = cleanStatus ?: previous?.status
        )
        seen[orderId] = next

        if (cleanStage != null) {
            onStageChange(orderId, cleanStage)
        }

        if (previous == null) return

        if (cleanStatus != null && previous.status != null && previous.status != cleanStatus) {
            schedulePaymentRefresh(orderId)
        }
    }

    private fun schedulePaymentRefresh(orderId: String) {
        paymentJobs[orderId]?.cancel()
        paymentJobs[orderId] = scope.launch {
            delay(paymentDebounceMs)
            onPaymentRefresh(orderId)
        }
    }

    fun dispose() {
        paymentJobs.values.forEach { it.cancel() }
        paymentJobs.clear()
        seen.clear()
    }

    companion object {
        const val DEFAULT_PAYMENT_DEBOUNCE_MS = 1000L
    }
}

class OrderStatusRealtimeListener(
    private val firebaseDatabase: FirebaseDatabase,
    private val tracker: OrderStatusChangeTracker,
    private val onPermissionError: () -> Unit
) {
    private val registrations = mutableListOf<Pair<DatabaseReference, ValueEventListener>>()
    private val loggedError = AtomicBoolean(false)

    fun subscribe(orderIds: List<String>) {
        dispose()
        val uniqueIds = orderIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        for (orderId in uniqueIds) {
            val ref = firebaseDatabase.getReference("orderStatus").child(orderId)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    if (!snapshot.exists() || snapshot.value == null) return
                    val stage = snapshot.child("stage").getValue(String::class.java)
                    val status = snapshot.child("status").getValue(String::class.java)
                    tracker.observe(orderId, stage, status)
                }

                override fun onCancelled(error: DatabaseError) {
                    if (loggedError.compareAndSet(false, true)) {
                        Log.w(TAG, "orderStatus listener failed (${error.code}): ${error.message}")
                    }
                    onPermissionError()
                }
            }
            ref.addValueEventListener(listener)
            registrations += ref to listener
        }
    }

    fun dispose() {
        registrations.forEach { (ref, listener) ->
            runCatching { ref.removeEventListener(listener) }
        }
        registrations.clear()
    }

    private companion object {
        const val TAG = "SpindleRealtime"
    }
}
