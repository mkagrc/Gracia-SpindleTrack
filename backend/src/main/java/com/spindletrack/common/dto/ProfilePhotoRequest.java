package com.spindletrack.common.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ProfilePhotoRequest(
        @NotBlank(message = "Choose a photo to upload.")
        @Size(max = 2000, message = "The photo URL is too long.")
        @Pattern(regexp = "^https://.+", message = "The photo URL must use HTTPS.")
        String photoUrl) {
}
