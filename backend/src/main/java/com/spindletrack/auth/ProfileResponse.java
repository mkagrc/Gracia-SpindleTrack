package com.spindletrack.auth;

import java.time.Instant;

public record ProfileResponse(
        String fullName,
        String email,
        String mobileNumber,
        String address,
        Instant createdAt,
        String role) {
}
