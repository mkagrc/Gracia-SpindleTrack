package com.spindletrack.common.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AccountRequestCreateRequest(
        @NotBlank(message = "Choose a request type.")
        @Pattern(regexp = "^(DEACTIVATE|DELETE)$", message = "Choose a valid request type.")
        String type,
        @Size(max = 500, message = "The reason must be 500 characters or fewer.")
        String reason) {
}
