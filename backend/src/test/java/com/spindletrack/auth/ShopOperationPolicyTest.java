package com.spindletrack.auth;

import com.spindletrack.common.util.ShopOperationPolicy;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class ShopOperationPolicyTest {
    private static final List<String> SHOP_OPERATION_PATHS = List.of(
            "/api/orders", "/api/services", "/api/staff-invitations", "/api/reports",
            "/api/shops/services", "/api/shops/services/service-string-7f9a/edit",
            "/api/shops/mine/staff", "/api/shops/mine/staff/invitations/invite-string-42/revoke");
    private static final List<String> INACTIVE_STATUSES = List.of("PENDING", "CHANGES_REQUESTED", "REJECTED", "WITHDRAWN", "DEACTIVATED");

    @Test
    void allShopOperationsAreBlockedForOwnersAndStaffUntilTheShopIsActive() {
        for (String role : List.of("OWNER", "STAFF")) {
            for (String status : INACTIVE_STATUSES) {
                for (String path : SHOP_OPERATION_PATHS) {
                    assertFalse(ShopOperationPolicy.mayUseShopOperations(role, status, "GET", path),
                            role + " with " + status + " shop should be blocked from " + path);
                }
            }
        }
    }

    @Test
    void activeOwnersAndStaffMayUseShopOperations() {
        for (String role : List.of("OWNER", "STAFF")) {
            for (String path : SHOP_OPERATION_PATHS) {
                assertTrue(ShopOperationPolicy.mayUseShopOperations(role, "ACTIVE", "GET", path));
            }
        }
    }

    @Test
    void inactiveOwnersCanSeeStatusEditRejectedRegistrationsAndOpenTheirDocuments() {
        for (String status : INACTIVE_STATUSES) {
            assertTrue(ShopOperationPolicy.mayUseShopOperations(
                    "OWNER", status, "GET", "/api/shops/mine/registration"));
            assertTrue(ShopOperationPolicy.mayUseShopOperations(
                    "OWNER", status, "PUT", "/api/shops/mine/registration"));
            assertTrue(ShopOperationPolicy.mayUseShopOperations(
                    "OWNER", status, "DELETE", "/api/shops/mine/registration/documents/doc-a7f9c2"));
            assertTrue(ShopOperationPolicy.mayUseShopOperations(
                    "OWNER", status, "GET", "/api/shops/documents/doc-a7f9c2"));
            assertTrue(ShopOperationPolicy.mayUseShopOperations(
                    "OWNER", status, "POST", "/api/shops/mine/registration/withdraw"));
        }
    }

    @Test
    void publicShopDirectoryIsAccessibleEvenForOwnersWithNonActiveShops() {
        for (String status : INACTIVE_STATUSES) {
            assertTrue(ShopOperationPolicy.mayUseShopOperations(
                    "OWNER", status, "GET", "/api/public/shops"),
                    "OWNER with " + status + " shop must reach public shop list");
            assertTrue(ShopOperationPolicy.mayUseShopOperations(
                    "OWNER", status, "GET", "/api/public/shops/shop-abc123"),
                    "OWNER with " + status + " shop must reach public shop detail");
        }
    }

    @Test
    void inactiveOwnersAndStaffCanAlwaysUseTheirOwnProfile() {
        for (String role : List.of("OWNER", "STAFF")) {
            for (String status : INACTIVE_STATUSES) {
                assertTrue(ShopOperationPolicy.mayUseShopOperations(role, status, "GET", "/api/me/profile"));
                assertTrue(ShopOperationPolicy.mayUseShopOperations(role, status, "PUT", "/api/me/profile"));
            }
        }
    }

    @Test
    void activeCustomersAndPlatformAdminsAreNotAffectedByShopStatus() {
        for (String role : List.of("CUSTOMER", "PLATFORM_ADMIN")) {
            for (String status : INACTIVE_STATUSES) {
                assertTrue(ShopOperationPolicy.mayUseShopOperations(role, status, "GET", "/api/reports"));
            }
        }
    }
}
