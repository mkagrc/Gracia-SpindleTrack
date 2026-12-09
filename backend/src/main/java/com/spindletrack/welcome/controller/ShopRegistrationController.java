package com.spindletrack.welcome.controller;

import com.spindletrack.welcome.service.RegistrationRateLimitService;
import com.spindletrack.welcome.dto.ShopRegistrationResponse;
import com.spindletrack.welcome.service.PublicClientAddressResolver;
import com.spindletrack.welcome.dto.ShopRegistrationRequest;
import com.spindletrack.welcome.dto.ShopRegistrationStatusResponse;
import com.spindletrack.welcome.service.ShopRegistrationService;

import com.spindletrack.security.FirebasePrincipal;

import com.spindletrack.common.dto.ShopHistoryEntry;
import com.spindletrack.common.dto.ShopDocumentMetadata;

import java.net.URI;
import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/shops")
public class ShopRegistrationController {
    private final ShopRegistrationService registrations;
    private final RegistrationRateLimitService rateLimit;
    private final PublicClientAddressResolver clientAddressResolver;

    public ShopRegistrationController(ShopRegistrationService registrations, RegistrationRateLimitService rateLimit,
            PublicClientAddressResolver clientAddressResolver) {
        this.registrations = registrations;
        this.rateLimit = rateLimit;
        this.clientAddressResolver = clientAddressResolver;
    }

    @PostMapping(value = "/register", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<ShopRegistrationResponse> register(@Valid @RequestPart("shop") ShopRegistrationRequest request,
            @RequestPart(value = "documents", required = false) List<MultipartFile> documents,
            @RequestParam(value = "documentTypes", required = false) List<String> documentTypes,
            @AuthenticationPrincipal FirebasePrincipal principal, HttpServletRequest servletRequest) {
        int attemptsToday = rateLimit.recordAttempt(clientAddressResolver.resolve(servletRequest));
        if (attemptsToday > 3) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                "You have reached the daily shop-registration limit.");
        ShopRegistrationResponse response = registrations.register(principal.uid(), request, documents, documentTypes);
        return ResponseEntity.created(URI.create("/api/shops/mine/registration")).body(response);
    }

    @GetMapping("/mine/registration")
    @PreAuthorize("hasRole('CUSTOMER') or hasRole('OWNER')")
    public ShopRegistrationStatusResponse registrationStatus(@AuthenticationPrincipal FirebasePrincipal principal) {
        return registrations.findMine(principal.uid());
    }

    @PutMapping(value = "/mine/registration", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('CUSTOMER') or hasRole('OWNER')")
    public ShopRegistrationResponse resubmit(@Valid @RequestPart("shop") ShopRegistrationRequest request,
            @RequestPart(value = "documents", required = false) List<MultipartFile> documents,
            @RequestParam(value = "documentTypes", required = false) List<String> documentTypes,
            @AuthenticationPrincipal FirebasePrincipal principal) {
        return registrations.resubmit(principal.uid(), request, documents, documentTypes);
    }

    @GetMapping("/mine/registration/history")
    @PreAuthorize("hasRole('CUSTOMER') or hasRole('OWNER')")
    public List<ShopHistoryEntry> history(@AuthenticationPrincipal FirebasePrincipal principal) {
        return registrations.findHistory(principal.uid());
    }

    @PostMapping("/mine/registration/withdraw")
    @PreAuthorize("hasRole('CUSTOMER') or hasRole('OWNER')")
    public ResponseEntity<Void> withdraw(@AuthenticationPrincipal FirebasePrincipal principal) {
        registrations.withdraw(principal.uid());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/mine/registration/start-new")
    @PreAuthorize("hasRole('CUSTOMER') or hasRole('OWNER')")
    public ResponseEntity<Void> startNewApplication(@AuthenticationPrincipal FirebasePrincipal principal) {
        registrations.startNewApplication(principal.uid());
        return ResponseEntity.noContent().build();
    }

    @PutMapping(value = "/mine/registration/documents/{documentId}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('CUSTOMER') or hasRole('OWNER')")
    public ShopDocumentMetadata replaceDocument(@PathVariable String documentId,
            @RequestPart("document") MultipartFile document,
            @RequestParam("documentType") String documentType,
            @AuthenticationPrincipal FirebasePrincipal principal) {
        return registrations.replaceDocument(principal.uid(), documentId, document, documentType);
    }

    @DeleteMapping("/mine/registration/documents/{documentId}")
    @PreAuthorize("hasRole('CUSTOMER') or hasRole('OWNER')")
    public ResponseEntity<Void> deleteRejectedDocument(@PathVariable String documentId,
            @AuthenticationPrincipal FirebasePrincipal principal) {
        registrations.deleteRejectedDocument(principal.uid(), documentId);
        return ResponseEntity.noContent().build();
    }
}
