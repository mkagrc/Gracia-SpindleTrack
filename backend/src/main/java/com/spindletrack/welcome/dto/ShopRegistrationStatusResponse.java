package com.spindletrack.welcome.dto;

import com.spindletrack.common.dto.ShopDocumentMetadata;

import java.time.LocalDateTime;
import java.util.List;

public record ShopRegistrationStatusResponse(
        String shopId,
        String shopName,
        String address,
        String contactNumber,
        String municipality,
        String province,
        String status,
        String rejectionReason,
        LocalDateTime registeredAt,
        List<ShopDocumentMetadata> documents,
        String businessType,
        String description,
        String businessEmail,
        Double latitude,
        Double longitude,
        String ownerFullName,
        LocalDateTime termsAcceptedAt,
        String termsVersion) {
    public ShopRegistrationStatusResponse(
            String shopId, String shopName, String address, String contactNumber, String municipality,
            String province, String status, String rejectionReason, LocalDateTime registeredAt,
            List<ShopDocumentMetadata> documents) {
        this(shopId, shopName, address, contactNumber, municipality, province, status, rejectionReason,
                registeredAt, documents, null, null, null, null, null, null, null, null);
    }

    public ShopRegistrationStatusResponse(
            String shopId, String shopName, String address, String contactNumber,
            String status, String rejectionReason, LocalDateTime registeredAt,
            List<ShopDocumentMetadata> documents) {
        this(shopId, shopName, address, contactNumber, null, null, status, rejectionReason, registeredAt,
                documents, null, null, null, null, null, null, null, null);
    }
}
