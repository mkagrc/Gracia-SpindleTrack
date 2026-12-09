package com.spindletrack.common.dto;

import com.spindletrack.common.model.ShopDocumentType;
import com.spindletrack.common.model.ShopDocumentCategory;

import org.springframework.web.multipart.MultipartFile;

public record ValidatedShopDocument(
        MultipartFile file,
        ShopDocumentType type,
        String originalFilename,
        long sizeBytes,
        ShopDocumentCategory category) {
    public ValidatedShopDocument withCategory(ShopDocumentCategory value) {
        return new ValidatedShopDocument(file, type, originalFilename, sizeBytes, value);
    }
}
