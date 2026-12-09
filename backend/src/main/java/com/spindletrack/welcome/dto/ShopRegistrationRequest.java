package com.spindletrack.welcome.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ShopRegistrationRequest(
        @NotBlank(message = "Enter your shop name.")
        @Size(max = 160, message = "Shop name must be 160 characters or fewer.")
        String shopName,
        @NotBlank(message = "Enter your shop address.")
        @Size(max = 500, message = "Address must be 500 characters or fewer.")
        String address,
        @NotBlank(message = "Enter a contact number.")
        @Pattern(regexp = "[0-9+() .-]{7,32}", message = "Enter a valid contact number.")
        String contactNumber,
        @Size(max = 160, message = "Municipality must be 160 characters or fewer.")
        String municipality,
        @Size(max = 160, message = "Province must be 160 characters or fewer.")
        String province,
        @NotBlank(message = "Choose your business type.")
        @Pattern(regexp = "SELF_SERVICE|FULL_SERVICE|PICKUP_DELIVERY", message = "Choose a valid business type.")
        String businessType,
        @Size(max = 300, message = "Description must be 300 characters or fewer.")
        String description,
        @NotBlank(message = "Enter a business email.")
        @Email(message = "Enter a valid business email.")
        @Size(max = 254, message = "Business email must be 254 characters or fewer.")
        String businessEmail,
        @NotNull(message = "Pick your shop location on the map.")
        @DecimalMin(value = "-90", message = "Latitude must be between -90 and 90.")
        @DecimalMax(value = "90", message = "Latitude must be between -90 and 90.")
        Double latitude,
        @NotNull(message = "Pick your shop location on the map.")
        @DecimalMin(value = "-180", message = "Longitude must be between -180 and 180.")
        @DecimalMax(value = "180", message = "Longitude must be between -180 and 180.")
        Double longitude,
        @NotBlank(message = "Enter the owner's full name.")
        @Size(max = 160, message = "Owner name must be 160 characters or fewer.")
        String ownerFullName,
        @AssertTrue(message = "Accept the Terms of Service and Privacy Policy to continue.")
        boolean acceptedTerms,
        @NotBlank(message = "A terms version is required.")
        @Size(max = 32, message = "Terms version must be 32 characters or fewer.")
        String termsVersion) {
    public ShopRegistrationRequest(String shopName, String address, String contactNumber) {
        this(shopName, address, contactNumber, null, null, null, null, null, null, null, null, false, null);
    }

    public ShopRegistrationRequest(String shopName, String address, String contactNumber, String municipality,
            String province) {
        this(shopName, address, contactNumber, municipality, province, null, null, null, null, null, null, false, null);
    }
}
