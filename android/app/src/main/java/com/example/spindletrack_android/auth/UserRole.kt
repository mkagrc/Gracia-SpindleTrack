package com.example.spindletrack_android.auth

enum class UserRole(val apiValue: String, val displayLabel: String) {
    CUSTOMER("CUSTOMER", "Customer"),
    STAFF("STAFF", "Staff"),
    OWNER("OWNER", "Owner"),
    PLATFORM_ADMIN("PLATFORM_ADMIN", "Platform Admin");

    companion object {
        fun fromApiValue(raw: String?): UserRole? {
            val normalized = raw?.trim()?.uppercase() ?: return null
            return entries.firstOrNull { it.apiValue == normalized }
        }
    }
}
