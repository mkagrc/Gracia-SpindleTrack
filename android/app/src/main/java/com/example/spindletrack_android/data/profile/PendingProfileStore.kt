package com.example.spindletrack_android.data.profile

import android.content.Context
import android.content.SharedPreferences
import com.example.spindletrack_android.data.api.ProfileResponse
import com.example.spindletrack_android.data.api.ProfileUpdateRequest
import com.example.spindletrack_android.data.api.SessionJson
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable

@Serializable
data class PendingProfileDraft(
    val fullName: String,
    val mobileNumber: String,
    val address: String
) {
    fun toUpdateRequest(): ProfileUpdateRequest = ProfileUpdateRequest(
        fullName = fullName,
        mobileNumber = mobileNumber,
        address = address
    )
}

interface PendingProfileStorage {
    fun save(uid: String, draft: PendingProfileDraft)
    fun read(uid: String): PendingProfileDraft?
    fun clear(uid: String)
    fun clearAll()
}

class SharedPrefsPendingProfileStorage(
    private val prefs: SharedPreferences
) : PendingProfileStorage {

    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    )

    override fun save(uid: String, draft: PendingProfileDraft) {
        if (uid.isBlank()) return
        runCatching {
            val encoded = SessionJson.json.encodeToString(PendingProfileDraft.serializer(), draft)
            prefs.edit().putString(keyFor(uid), encoded).apply()
        }
    }

    override fun read(uid: String): PendingProfileDraft? {
        if (uid.isBlank()) return null
        val raw = prefs.getString(keyFor(uid), null) ?: return null
        return runCatching {
            SessionJson.json.decodeFromString(PendingProfileDraft.serializer(), raw)
        }.getOrNull()
    }

    override fun clear(uid: String) {
        if (uid.isBlank()) return
        prefs.edit().remove(keyFor(uid)).apply()
    }

    override fun clearAll() {
        prefs.edit().clear().apply()
    }

    private fun keyFor(uid: String): String = "$KEY_PREFIX$uid"

    private companion object {
        const val PREFS_NAME = "spindletrack_pending_profile"
        const val KEY_PREFIX = "pending_profile_"
    }
}

class PendingProfileApplier(
    private val storage: PendingProfileStorage,
    private val updateProfile: suspend (ProfileUpdateRequest) -> ProfileResponse
) {
    /**
     * Applies any saved pending profile draft for [uid] and clears it on success.
     * Leaves the draft untouched if [updateProfile] fails so the next verified sign-in retries it.
     */
    suspend fun applyIfPresent(uid: String): ProfileResponse? {
        val draft = storage.read(uid) ?: return null
        return try {
            val saved = updateProfile(draft.toUpdateRequest())
            storage.clear(uid)
            saved
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }
    }

    fun saveDraft(uid: String, draft: PendingProfileDraft) {
        storage.save(uid, draft)
    }

    fun clearAll() {
        storage.clearAll()
    }
}
