package com.spindletrack.common.controller;

import com.spindletrack.common.dto.ProfilePhotoRequest;
import com.spindletrack.common.dto.ProfileUpdateRequest;
import com.spindletrack.common.dto.ProfileResponse;
import com.spindletrack.common.service.AuthService;
import com.spindletrack.security.FirebasePrincipal;

import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/me")
public class MeProfileController {
    private final AuthService authService;

    public MeProfileController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping("/profile")
    public ProfileResponse getProfile(@AuthenticationPrincipal FirebasePrincipal principal) {
        return authService.getProfile(principal);
    }

    @PutMapping("/profile")
    public ProfileResponse updateProfile(@AuthenticationPrincipal FirebasePrincipal principal,
            @Valid @RequestBody ProfileUpdateRequest request) {
        return authService.updateProfile(principal, request);
    }

    @PutMapping("/profile/photo")
    public ProfileResponse updatePhoto(@AuthenticationPrincipal FirebasePrincipal principal,
            @Valid @RequestBody ProfilePhotoRequest request) {
        return authService.updatePhoto(principal, request);
    }

    @DeleteMapping("/profile/photo")
    public ProfileResponse removePhoto(@AuthenticationPrincipal FirebasePrincipal principal) {
        return authService.removePhoto(principal);
    }
}
