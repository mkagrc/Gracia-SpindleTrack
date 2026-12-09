package com.spindletrack.auth;

import com.spindletrack.welcome.controller.ShopRegistrationController;
import com.spindletrack.welcome.service.RegistrationRateLimitService;
import com.spindletrack.welcome.dto.ShopRegistrationResponse;
import com.spindletrack.welcome.service.PublicClientAddressResolver;
import com.spindletrack.welcome.dto.ShopRegistrationStatusResponse;
import com.spindletrack.welcome.service.ShopRegistrationService;

import com.spindletrack.security.FirebaseTokenVerifier;
import com.spindletrack.security.FirebasePrincipal;

import com.spindletrack.common.repository.UserAccountRepository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;

import com.spindletrack.security.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockPart;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

@WebMvcTest(ShopRegistrationController.class)
@Import(SecurityConfig.class)
class ShopRegistrationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ShopRegistrationService registrations;

    @MockitoBean
    private RegistrationRateLimitService rateLimit;

    @MockitoBean
    private PublicClientAddressResolver clientAddressResolver;

    @MockitoBean
    private FirebaseTokenVerifier firebaseTokenVerifier;

    @MockitoBean
    private UserAccountRepository userAccountRepository;

    @Test
    void browserStyleMultipartBindsTextDocumentTypes() throws Exception {
        when(rateLimit.recordAttempt(any())).thenReturn(1);
        when(registrations.register(anyString(), any(), anyList(), anyList()))
                .thenReturn(new ShopRegistrationResponse("shop-1", "Fresh Fold", "PENDING", "Submitted."));
        mockMvc.perform(browserRegisterRequest().with(authentication(customerAuth())))
                .andExpect(status().isCreated());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<String>> types = ArgumentCaptor.forClass(List.class);
        verify(registrations).register(eq("firebase-uid"), any(), anyList(), types.capture());
        assertEquals(List.of("BUSINESS_PERMIT", "OWNER_ID"), types.getValue());
    }

    @Test
    void applicantCanRegisterThenReadThePendingApplicationStatus() throws Exception {
        when(rateLimit.recordAttempt(any())).thenReturn(1);
        when(registrations.register(anyString(), any(), anyList(), anyList()))
                .thenReturn(new ShopRegistrationResponse("shop-1", "Kimoom", "PENDING", "Submitted."));
        when(registrations.findMine("firebase-uid")).thenReturn(new ShopRegistrationStatusResponse(
                "shop-1", "Kimoom", "123 Main St", "09171234567", "Cebu City", "Cebu", "PENDING",
                null, null, List.of()));

        mockMvc.perform(browserRegisterRequest().with(authentication(customerAuth())))
                .andExpect(status().isCreated());
        mockMvc.perform(get("/api/shops/mine/registration").with(authentication(customerAuth())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    private static MockMultipartHttpServletRequestBuilder browserRegisterRequest() {
        String shopJson = """
                {"shopName":"Fresh Fold","address":"123 Main St","contactNumber":"09171234567",
                 "municipality":"Cebu City","province":"Cebu","businessType":"FULL_SERVICE",
                 "businessEmail":"owner@example.com","latitude":10.3157,"longitude":123.8854,
                 "ownerFullName":"Maria Owner","acceptedTerms":true,"termsVersion":"2026-01"}
                """;
        return multipart("/api/shops/register")
                .part(new MockPart("shop", null, shopJson.getBytes(StandardCharsets.UTF_8), MediaType.APPLICATION_JSON))
                .file(new MockMultipartFile("documents", "permit.pdf", MediaType.APPLICATION_PDF_VALUE,
                        "permit".getBytes(StandardCharsets.UTF_8)))
                .file(new MockMultipartFile("documents", "owner-id.png", MediaType.IMAGE_PNG_VALUE,
                        "id".getBytes(StandardCharsets.UTF_8)))
                .part(new MockPart("documentTypes", "BUSINESS_PERMIT".getBytes(StandardCharsets.UTF_8)))
                .part(new MockPart("documentTypes", "OWNER_ID".getBytes(StandardCharsets.UTF_8)));
    }

    private static UsernamePasswordAuthenticationToken customerAuth() {
        FirebasePrincipal principal = new FirebasePrincipal("firebase-uid", "owner@example.com", "Maria Owner",
                "user-1", "CUSTOMER", null, null);
        return new UsernamePasswordAuthenticationToken(principal, null,
                List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));
    }
}
