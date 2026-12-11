package com.spindletrack.common.dto;

import java.time.Instant;

public record ProfileResponse(
        String fullName,
        String email,
        String mobileNumber,
        String address,
        Double latitude,
        Double longitude,
        Instant createdAt,
        String role,
        String locationPrecision) {
}
