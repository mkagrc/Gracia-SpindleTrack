package com.spindletrack.auth;

import java.time.LocalDateTime;

public record ShopHistoryEntry(
        String id,
        String action,
        String reason,
        String actedBy,
        LocalDateTime actedAt) {
}
