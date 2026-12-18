package com.example.spindletrack_android.navigation

import android.net.Uri
import com.example.spindletrack_android.auth.UserRole

object AppRoute {
    const val CHECKING = "checking"
    const val LOGIN = "login"
    const val CREATE_ACCOUNT = "create-account"
    const val FORGOT_PASSWORD = "forgot-password"
    const val PUBLIC_TRACK_ORDER = "track-order"
    const val ACCEPT_INVITATION = "accept-invitation"
    const val CUSTOMER_HOME = "home/customer"
    const val ORDER_DETAIL = "order-detail/{orderId}"
    const val SHOP_DETAIL = "shop-detail/{shopId}"
    const val STAFF_HOME = "home/staff"
    const val STAFF_ORDER_DETAIL = "staff/order-detail/{orderId}"
    const val OWNER_HOME = "home/owner"
    const val OWNER_ORDER_DETAIL = "owner/order-detail/{orderId}"
    const val PLATFORM_ADMIN_HOME = "home/admin"
    const val REGISTER_SHOP = "register-shop"
    const val REGISTRATION_STATUS = "shop-registration"

    fun orderDetailRoute(orderId: String): String =
        "order-detail/${Uri.encode(orderId)}"

    fun staffOrderDetailRoute(orderId: String): String =
        "staff/order-detail/${Uri.encode(orderId)}"

    fun ownerOrderDetailRoute(orderId: String): String =
        "owner/order-detail/${Uri.encode(orderId)}"

    fun shopDetailRoute(shopId: String): String =
        "shop-detail/${Uri.encode(shopId)}"

    fun routeFor(role: UserRole): String = when (role) {
        UserRole.CUSTOMER -> CUSTOMER_HOME
        UserRole.STAFF -> STAFF_HOME
        UserRole.OWNER -> OWNER_HOME
        UserRole.PLATFORM_ADMIN -> PLATFORM_ADMIN_HOME
    }

    fun routeForRoleName(roleName: String?): String? =
        UserRole.fromApiValue(roleName)?.let(::routeFor)
}
