package com.example.spindletrack_android.data.checkout

import android.util.Log
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Listens for checkout-draft changes on RTDB (`checkoutDrafts/customers/{uid}`).
 * The mirror only holds a summary, so every event asks the caller to refetch the active draft.
 */
class CheckoutDraftRealtimeListener(
    private val firebaseDatabase: FirebaseDatabase,
    private val customerUid: String,
    private val onChanged: () -> Unit,
    private val onPermissionError: () -> Unit
) {
    private var reference: com.google.firebase.database.DatabaseReference? = null
    private var listener: ValueEventListener? = null
    private val loggedError = AtomicBoolean(false)

    fun subscribe() {
        dispose()
        val cleanUid = customerUid.trim()
        if (cleanUid.isEmpty()) return
        val ref = firebaseDatabase.getReference("checkoutDrafts").child("customers").child(cleanUid)
        val valueListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                onChanged()
            }

            override fun onCancelled(error: DatabaseError) {
                if (loggedError.compareAndSet(false, true)) {
                    Log.w(TAG, "checkoutDrafts listener failed (${error.code}): ${error.message}")
                }
                onPermissionError()
            }
        }
        ref.addValueEventListener(valueListener)
        reference = ref
        listener = valueListener
    }

    fun dispose() {
        val ref = reference
        val current = listener
        if (ref != null && current != null) {
            runCatching { ref.removeEventListener(current) }
        }
        reference = null
        listener = null
    }

    private companion object {
        const val TAG = "SpindleRealtime"
    }
}
