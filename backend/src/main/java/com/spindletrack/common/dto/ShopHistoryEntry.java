package com.spindletrack.common.dto;

import java.time.LocalDateTime;

public record ShopHistoryEntry(
        String id,
        String action,
        String reason,
        String actedBy,
        LocalDateTime actedAt) {
}
