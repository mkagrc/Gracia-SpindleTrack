package com.spindletrack.common.model;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

public enum ShopDocumentCategory {
    VALID_ID("Valid government ID", true),
    BUSINESS_PERMIT("Business permit / Mayor's permit", true),
    DTI_SEC("DTI or SEC registration", false),
    BIR_2303("BIR Certificate of Registration 2303", false),
    SHOP_PHOTO_OR_ADDRESS("Shop photo or proof of address", false),
    OTHER("Unlabeled", false);

    private final String label;
    private final boolean required;

    ShopDocumentCategory(String label, boolean required) {
        this.label = label;
        this.required = required;
    }

    public String label() { return label; }
    public boolean required() { return required; }

    public static Optional<ShopDocumentCategory> parse(String value) {
        if (value == null || value.isBlank()) return Optional.empty();
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        return Arrays.stream(values()).filter(category -> category.name().equals(normalized)).findFirst();
    }

    public static String labelOf(String value) {
        return parse(value).map(ShopDocumentCategory::label).orElse("Unlabeled");
    }

    public static boolean isRequired(String value) {
        return parse(value).map(ShopDocumentCategory::required).orElse(false);
    }
}
