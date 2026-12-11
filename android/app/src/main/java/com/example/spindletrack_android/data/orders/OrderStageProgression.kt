package com.example.spindletrack_android.data.orders

import java.util.Locale

object OrderStageProgression {
    /**
     * Keeps a realtime stage override only while it is ahead of the REST stage,
     * so a stale refetch cannot move the UI backwards.
     */
    fun retainOverride(restStage: String?, liveOverride: String?): String? {
        if (liveOverride.isNullOrBlank()) return null
        if (restStage.isNullOrBlank()) return liveOverride
        val normalizedRest = restStage.trim().uppercase(Locale.ROOT)
        if (normalizedRest == "CANCELLED") return null
        val restIndex = LaundryStage.indexOf(normalizedRest)
        val liveIndex = LaundryStage.indexOf(liveOverride)
        return if (liveIndex > restIndex) liveOverride else null
    }
}
