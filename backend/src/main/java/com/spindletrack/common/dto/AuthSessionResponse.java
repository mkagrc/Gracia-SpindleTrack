package com.spindletrack.common.dto;

public record AuthSessionResponse(
        String userId,
        String fullName,
        String email,
        String role,
        String shopId,
        String shopStatus,
        ShopInfo shop,
        String pendingShopId,
        Double latitude,
        Double longitude,
        String photoUrl) {
    public AuthSessionResponse(String userId, String fullName, String email, String role, String shopId,
            String shopStatus, ShopInfo shop, String pendingShopId, Double latitude, Double longitude) {
        this(userId, fullName, email, role, shopId, shopStatus, shop, pendingShopId, latitude, longitude, null);
    }
    public AuthSessionResponse(String userId, String fullName, String email, String role, String shopId,
            String shopStatus, ShopInfo shop, String pendingShopId) {
        this(userId, fullName, email, role, shopId, shopStatus, shop, pendingShopId, null, null, null);
    }
    public AuthSessionResponse(String userId, String fullName, String email, String role, String shopId,
            String shopStatus, ShopInfo shop) {
        this(userId, fullName, email, role, shopId, shopStatus, shop, null, null, null, null);
    }
    public record ShopInfo(String id, String name, String status, String profileImageUrl) {
        public ShopInfo(String id, String name, String status) { this(id, name, status, null); }
    }
}
