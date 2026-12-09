package com.spindletrack.common.dto;

public record AuthSessionResponse(
        String userId,
        String fullName,
        String email,
        String role,
        String shopId,
        String shopStatus,
        ShopInfo shop,
        String pendingShopId) {
    public AuthSessionResponse(String userId, String fullName, String email, String role, String shopId,
            String shopStatus, ShopInfo shop) {
        this(userId, fullName, email, role, shopId, shopStatus, shop, null);
    }
    public record ShopInfo(String id, String name, String status, String profileImageUrl) {
        public ShopInfo(String id, String name, String status) { this(id, name, status, null); }
    }
}
