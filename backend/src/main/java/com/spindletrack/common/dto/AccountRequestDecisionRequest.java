package com.spindletrack.common.dto;

import jakarta.validation.constraints.Size;

public record AccountRequestDecisionRequest(
        @Size(max = 500, message = "The reason must be 500 characters or fewer.")
        String reason) {
}
