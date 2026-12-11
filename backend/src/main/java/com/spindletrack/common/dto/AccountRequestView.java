package com.spindletrack.common.dto;

import java.time.LocalDateTime;

public record AccountRequestView(
        String userId,
        String type,
        String status,
        String reason,
        String decisionReason,
        String fullName,
        String email,
        String role,
        LocalDateTime createdAt,
        LocalDateTime decidedAt,
        String lastError) {
}
