package com.spindletrack.owner.controller;

import com.spindletrack.owner.service.OwnerShopService;

import com.spindletrack.security.SecurityConfig;
import com.spindletrack.security.FirebasePrincipal;

import com.spindletrack.common.service.ShopRatingService;
import com.spindletrack.common.dto.ShopDocumentDownload;
import com.spindletrack.common.service.NominatimReverseGeocoder;

import jakarta.validation.Valid;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/shops/mine")
@PreAuthorize("hasRole('OWNER')")
public class OwnerShopController {
    private final OwnerShopService shops;
    private final ShopRatingService ratings;
    private final NominatimReverseGeocoder geocoder;

    public OwnerShopController(OwnerShopService shops, ShopRatingService ratings, NominatimReverseGeocoder geocoder) {
        this.shops = shops;
        this.ratings = ratings;
        this.geocoder = geocoder;
    }

    // ── Shop profile ──────────────────────────────────────────────────────────

    @GetMapping
    public OwnerShopService.ShopProfile get(@AuthenticationPrincipal FirebasePrincipal principal) {
        return shops.getMine(principal.shopId());
    }

    @PutMapping
    public OwnerShopService.ShopProfile update(
            @Valid @RequestBody OwnerShopService.UpdateRequest request,
            @AuthenticationPrincipal FirebasePrincipal principal) {
        return shops.updateMine(principal.shopId(), request);
    }

    /**
     * GET /api/shops/mine/geocode?q=...
     * Forward geocodes the owner's typed address (Philippines only) so the pin
     * picker can jump to it. Returns an empty result rather than an error when
     * Nominatim has no match.
     */
    @GetMapping("/geocode")
    public NominatimReverseGeocoder.ForwardResult geocode(@RequestParam("q") String query) {
        return geocoder.search(query);
    }

    /** Read-only rating summary for the signed-in owner's shop. */
    @GetMapping("/ratings")
    public ShopRatingService.ShopRatingSummary ratingSummary(
            @AuthenticationPrincipal FirebasePrincipal principal) {
        return ratings.shopSummary(principal.shopId());
    }

    // ── Profile image (upload / delete) ─────────────────────────────────────

    /**
     * POST /api/shops/mine/profile-image
     * Replaces (or sets) the shop's profile image. Accepts multipart/form-data
     * with a part named "image". Validates via magic bytes: JPG, PNG, or WebP only;
     * max 2 MB. Returns the updated ShopProfile.
     */
    @PostMapping(value = "/profile-image", consumes = "multipart/form-data")
    public OwnerShopService.ShopProfile uploadProfileImage(
            @RequestPart("image") MultipartFile image,
            @AuthenticationPrincipal FirebasePrincipal principal) {
        return shops.uploadProfileImage(principal.shopId(), image);
    }

    /**
     * DELETE /api/shops/mine/profile-image
     * Removes the shop's profile image. Returns the updated ShopProfile
     * (profileImageUrl will be null).
     */
    @DeleteMapping("/profile-image")
    public OwnerShopService.ShopProfile removeProfileImage(
            @AuthenticationPrincipal FirebasePrincipal principal) {
        return shops.removeProfileImage(principal.shopId());
    }
}

/**
 * Serves the profile image for any shop. Permit-all in SecurityConfig so it
 * works for public pages (customer shop listings) without authentication.
 * Returns 404 when the shop has no profile image.
 */
@RestController
@RequestMapping("/api/shops/profile-image")
class ShopProfileImageController {
    private final OwnerShopService shops;

    ShopProfileImageController(OwnerShopService shops) { this.shops = shops; }

    @GetMapping("/{shopId}")
    public ResponseEntity<InputStreamResource> serve(@PathVariable String shopId) {
        ShopDocumentDownload image = shops.openProfileImage(shopId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(image.contentType()))
                .cacheControl(CacheControl.noCache())
                .header("X-Content-Type-Options", "nosniff")
                .body(new InputStreamResource(image.content()));
    }
}
