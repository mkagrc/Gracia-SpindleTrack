package com.example.spindletrack_android

import com.example.spindletrack_android.auth.UserRole
import com.example.spindletrack_android.navigation.AppRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RoleRoutingTest {

    @Test
    fun `maps all supported roles to distinct home routes`() {
        assertEquals(AppRoute.CUSTOMER_HOME, AppRoute.routeFor(UserRole.CUSTOMER))
        assertEquals(AppRoute.STAFF_HOME, AppRoute.routeFor(UserRole.STAFF))
        assertEquals(AppRoute.OWNER_HOME, AppRoute.routeFor(UserRole.OWNER))
        assertEquals(AppRoute.PLATFORM_ADMIN_HOME, AppRoute.routeFor(UserRole.PLATFORM_ADMIN))
    }

    @Test
    fun `maps raw backend role strings to expected routes`() {
        assertEquals(AppRoute.CUSTOMER_HOME, AppRoute.routeForRoleName("CUSTOMER"))
        assertEquals(AppRoute.STAFF_HOME, AppRoute.routeForRoleName("staff"))
        assertEquals(AppRoute.OWNER_HOME, AppRoute.routeForRoleName(" OWNER "))
        assertEquals(AppRoute.PLATFORM_ADMIN_HOME, AppRoute.routeForRoleName("PLATFORM_ADMIN"))
    }

    @Test
    fun `returns null for unknown or blank roles`() {
        assertNull(AppRoute.routeForRoleName(null))
        assertNull(AppRoute.routeForRoleName(""))
        assertNull(AppRoute.routeForRoleName("   "))
        assertNull(AppRoute.routeForRoleName("UNKNOWN_ROLE"))
    }
}
