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
        Double latitude,
        Double longitude,
        Instant createdAt,
        String pendingShopId,
        String locationPrecision) {
    public UserAccount(String id, String firebaseUid, String fullName, String email, String role,
            boolean active, String shopId, String shopStatus, String mobileNumber, String address, Instant createdAt) {
        this(id, firebaseUid, fullName, email, role, active, shopId, shopStatus, mobileNumber, address, null, null,
                createdAt, null, null);
    }
    public UserAccount(String id, String firebaseUid, String fullName, String email, String role,
            boolean active, String shopId, String shopStatus, String mobileNumber, String address, Instant createdAt,
            String pendingShopId) {
        this(id, firebaseUid, fullName, email, role, active, shopId, shopStatus, mobileNumber, address, null, null,
                createdAt, pendingShopId, null);
    }
    public UserAccount(String id, String firebaseUid, String fullName, String email, String role,
            boolean active, String shopId, String shopStatus, String mobileNumber, String address,
            Double latitude, Double longitude, Instant createdAt, String pendingShopId) {
        this(id, firebaseUid, fullName, email, role, active, shopId, shopStatus, mobileNumber, address,
                latitude, longitude, createdAt, pendingShopId, null);
    }
    public UserAccount(String id, String firebaseUid, String fullName, String email, String role,
            boolean active, String shopId, String shopStatus) {
        this(id, firebaseUid, fullName, email, role, active, shopId, shopStatus, null, null, null, null, null, null, null);
    }
}
