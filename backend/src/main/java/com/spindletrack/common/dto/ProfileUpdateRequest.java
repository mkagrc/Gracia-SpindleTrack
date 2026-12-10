package com.spindletrack.common.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ProfileUpdateRequest(
        @NotBlank(message = "Full name is required.")
        @Size(max = 160, message = "Full name must be 160 characters or fewer.")
        String fullName,
        @Size(max = 32, message = "Mobile number must be 32 characters or fewer.")
        String mobileNumber,
        @Size(max = 500, message = "Address must be 500 characters or fewer.")
        String address,
        Double latitude,
        Double longitude,
        @Pattern(regexp = "(?i)^(GPS|ADDRESS|BARANGAY|CITY|NONE)?$", message = "Location precision is not valid.")
        String locationPrecision) {
    public ProfileUpdateRequest(String fullName, String mobileNumber, String address) {
        this(fullName, mobileNumber, address, null, null, null);
    }
    public ProfileUpdateRequest(String fullName, String mobileNumber, String address, Double latitude,
            Double longitude) {
        this(fullName, mobileNumber, address, latitude, longitude, null);
    }
}
