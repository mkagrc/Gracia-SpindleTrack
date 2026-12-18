package com.example.spindletrack_android.data.invitations

import android.content.Context

class InvitationReturnStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )

    fun remember(target: String) {
        val validated = InvitationRules.validatedReturnTarget(target) ?: return
        preferences.edit().putString(InvitationRules.RETURN_KEY, validated).apply()
    }

    fun current(): String? =
        InvitationRules.validatedReturnTarget(preferences.getString(InvitationRules.RETURN_KEY, null))

    fun pending(): PendingInvitation? {
        val target = current() ?: return null
        return PendingInvitation(
            token = InvitationRules.tokenFromReturnPath(target),
            returnPath = target
        )
    }

    fun clear() {
        preferences.edit().remove(InvitationRules.RETURN_KEY).apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "spindletrack_invitations"
    }
}
