package com.spindletrack.common.dto;

import java.time.LocalDateTime;

public record DeactivatedAccountView(
        String userId,
        String fullName,
        String email,
        String role,
        LocalDateTime deactivatedAt) {
}
