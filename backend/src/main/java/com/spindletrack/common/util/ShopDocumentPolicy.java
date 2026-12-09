package com.spindletrack.common.util;

import com.spindletrack.common.dto.ValidatedShopDocument;
import com.spindletrack.common.model.ShopDocumentCategory;
import com.spindletrack.common.dto.ShopDocumentMetadata;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Component
public class ShopDocumentPolicy {
    public static final int MAX_FILES_PER_REGISTRATION = 5;
    private final ShopDocumentValidator validator;

    public ShopDocumentPolicy(ShopDocumentValidator validator) {
        this.validator = validator;
    }

    public List<ValidatedShopDocument> validateInitial(List<MultipartFile> uploads, List<String> documentTypes) {
        List<MultipartFile> files = normalize(uploads);
        requireCount(0, files.size());
        if (files.isEmpty()) {
            throw badRequest("Upload your valid government ID and business permit to register your shop.");
        }
        List<ValidatedShopDocument> validated = validateFiles(files, documentTypes, Set.of());
        requireRequiredTypes(typesOfNamedMetadata(List.of()), validated);
        return validated;
    }

    public List<ValidatedShopDocument> validateResubmission(
            String shopStatus,
            List<ShopDocumentMetadata> existingDocuments,
            List<MultipartFile> uploads,
            List<String> documentTypes) {
        requireRejectedForDocumentEdit(shopStatus);
        List<MultipartFile> files = normalize(uploads);
        List<ShopDocumentMetadata> existing = existingDocuments == null ? List.of() : existingDocuments;
        requireCount(existing.size(), files.size());
        if (existing.isEmpty() && files.isEmpty()) {
            throw badRequest("A resubmission must include a valid government ID and business permit.");
        }
        List<ValidatedShopDocument> validated = validateFiles(files, documentTypes, typesOfNamedMetadata(existing));
        requireRequiredTypes(typesOfNamedMetadata(existing), validated);
        return validated;
    }

    public ValidatedShopDocument validateReplacement(
            ShopDocumentMetadata existing,
            MultipartFile upload,
            String documentType) {
        if (existing == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Document was not found.");
        }
        String existingType = existing.documentType();
        String requested = documentType == null ? "" : documentType.trim();
        if (!"OTHER".equalsIgnoreCase(existingType) && !existingType.equalsIgnoreCase(requested)) {
            throw badRequest("Replacement must keep the existing document type (" + ShopDocumentCategory.labelOf(existingType) + ").");
        }
        ShopDocumentCategory category = ShopDocumentCategory.parse(requested)
                .filter(value -> value != ShopDocumentCategory.OTHER)
                .orElseThrow(() -> badRequest("Choose a labeled document type for the replacement file."));
        return validator.validate(upload).withCategory(category);
    }

    public void requireRejectedForDocumentEdit(String shopStatus) {
        if (!"REJECTED".equals(shopStatus) && !"CHANGES_REQUESTED".equals(shopStatus)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "Documents can only be changed for a rejected shop registration.");
        }
    }

    public void requireApprovalDocuments(List<ShopDocumentMetadata> documents) {
        Set<String> present = typesOfNamedMetadata(documents == null ? List.of() : documents);
        if (!missingRequired(present).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This shop cannot be approved until both a valid government ID and a business permit are on file.");
        }
    }

    private static void requireRequiredTypes(Set<String> existing, List<ValidatedShopDocument> uploads) {
        Set<String> combined = new LinkedHashSet<>(existing);
        uploads.forEach(document -> combined.add(document.category().name()));
        List<String> missing = missingRequired(combined);
        if (!missing.isEmpty()) {
            throw badRequest("Missing required document: " + String.join(", ", missing) + ".");
        }
    }

    private static List<String> missingRequired(Set<String> types) {
        List<String> missing = new ArrayList<>();
        for (ShopDocumentCategory category : ShopDocumentCategory.values()) {
            if (category.required() && !types.contains(category.name())) {
                missing.add(category.label());
            }
        }
        return missing;
    }

    private static void requireCount(int existingCount, int newCount) {
        if (existingCount < 0 || newCount < 0 || existingCount + newCount > MAX_FILES_PER_REGISTRATION) {
            throw badRequest("A shop registration can have no more than five verification documents.");
        }
    }

    private List<ValidatedShopDocument> validateFiles(
            List<MultipartFile> files,
            List<String> documentTypes,
            Set<String> existingTypes) {
        List<String> types = documentTypes == null ? List.of() : documentTypes;
        if (types.size() != files.size()) {
            throw badRequest("Choose a document type for each uploaded file.");
        }
        Set<String> seen = new LinkedHashSet<>();
        List<ValidatedShopDocument> validated = new ArrayList<>(files.size());
        for (int index = 0; index < files.size(); index++) {
            ShopDocumentCategory category = ShopDocumentCategory.parse(types.get(index))
                    .orElseThrow(() -> badRequest("Choose a valid document type for each uploaded file."));
            if (category == ShopDocumentCategory.OTHER) {
                throw badRequest("Choose a labeled document type for this file.");
            }
            if (existingTypes.contains(category.name()) || !seen.add(category.name())) {
                throw badRequest("Only one file is allowed for " + category.label()
                        + ". Replace the existing file instead.");
            }
            validated.add(validator.validate(files.get(index)).withCategory(category));
        }
        return List.copyOf(validated);
    }

    private static Set<String> typesOfNamedMetadata(List<ShopDocumentMetadata> documents) {
        Set<String> types = new LinkedHashSet<>();
        for (ShopDocumentMetadata document : documents) {
            ShopDocumentCategory.parse(document.documentType()).ifPresent(category -> {
                if (category != ShopDocumentCategory.OTHER) types.add(category.name());
            });
        }
        return types;
    }

    private static List<MultipartFile> normalize(List<MultipartFile> uploads) {
        return uploads == null ? List.of() : uploads;
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
