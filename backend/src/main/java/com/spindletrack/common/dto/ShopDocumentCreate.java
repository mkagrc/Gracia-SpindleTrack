package com.spindletrack.common.dto;

public record ShopDocumentCreate(
        String documentType,
        String originalFilename,
        String storedFilename,
        String contentType,
        long sizeBytes,
        String uploadedBy) {
}
