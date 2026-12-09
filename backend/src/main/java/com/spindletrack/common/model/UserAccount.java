package com.spindletrack.common.model;

import java.time.Instant;

public record UserAccount(
        String id,
        String firebaseUid,
        String fullName,
        String email,
        String role,
        boolean active,
        String shopId,
        String shopStatus,
        String mobileNumber,
        String address,
        Instant createdAt,
        String pendingShopId) {
    public UserAccount(String id, String firebaseUid, String fullName, String email, String role,
            boolean active, String shopId, String shopStatus, String mobileNumber, String address, Instant createdAt) {
        this(id, firebaseUid, fullName, email, role, active, shopId, shopStatus, mobileNumber, address, createdAt, null);
    }
    public UserAccount(String id, String firebaseUid, String fullName, String email, String role,
            boolean active, String shopId, String shopStatus) {
        this(id, firebaseUid, fullName, email, role, active, shopId, shopStatus, null, null, null, null);
    }
}
