package com.example.spindletrack_android.data.staff

import android.util.Log
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Mirrors checkoutDrafts/shops/{shopId}/{draftId} and asks the caller to refetch
 * the authoritative draft through the REST API, like the website does.
 */
class CheckoutDraftRealtimeListener(
    private val firebaseDatabase: FirebaseDatabase,
    private val shopId: String?,
    private val onDraftChanged: () -> Unit,
    private val onPermissionError: () -> Unit
) {
    private var reference: DatabaseReference? = null
    private var listener: ValueEventListener? = null
    private val loggedError = AtomicBoolean(false)

    fun subscribe(draftId: String) {
        dispose()
        val shop = shopId?.trim().orEmpty()
        if (shop.isEmpty() || draftId.isBlank()) return
        val ref = firebaseDatabase.getReference("checkoutDrafts").child("shops").child(shop).child(draftId)
        val valueListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                onDraftChanged()
            }

            override fun onCancelled(error: DatabaseError) {
                if (loggedError.compareAndSet(false, true)) {
                    Log.w(TAG, "checkoutDraft listener failed (${error.code}): ${error.message}")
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
        val valueListener = listener
        if (ref != null && valueListener != null) {
            runCatching { ref.removeEventListener(valueListener) }
        }
        reference = null
        listener = null
    }

    private companion object {
        const val TAG = "SpindleRealtime"
    }
}
