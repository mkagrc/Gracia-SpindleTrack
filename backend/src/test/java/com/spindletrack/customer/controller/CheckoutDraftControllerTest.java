package com.spindletrack.customer.controller;

import com.spindletrack.common.controller.CheckoutDraftController;
import com.spindletrack.common.repository.UserAccountRepository;
import com.spindletrack.common.service.ShopOrderService;
import com.spindletrack.security.FirebasePrincipal;
import com.spindletrack.security.FirebaseTokenVerifier;
import com.spindletrack.security.SecurityConfig;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest({CheckoutDraftController.class, CustomerCheckoutDraftController.class})
@Import(SecurityConfig.class)
class CheckoutDraftControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean ShopOrderService orders;
    @MockitoBean FirebaseTokenVerifier verifier;
    @MockitoBean UserAccountRepository users;

    @Test
    void staffCanConfirmACheckoutButOtherRolesCannot() throws Exception {
        when(orders.createCheckoutDraft(any(), any())).thenReturn(draft("AWAITING_PAYMENT"));
        String body = """
                {"customerName":"A Person","mobile":"09171234567","serviceId":"svc-1","quantity":2.35,
                 "paymentMethodPreference":"ONLINE","paymentTiming":"PAY_NOW",
                 "customerEmail":"customer@example.com","clientRequestId":"00000000-0000-4000-8000-000000000301"}
                """;

        mvc.perform(post("/api/shops/checkout-drafts").with(authentication(auth("STAFF")))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AWAITING_PAYMENT"))
                .andExpect(jsonPath("$.quantityUnit").value("kg"))
                .andExpect(jsonPath("$.totalPrice").value(35.25));

        for (String role : List.of("CUSTOMER", "OWNER", "PLATFORM_ADMIN")) {
            mvc.perform(post("/api/shops/checkout-drafts").with(authentication(auth(role)))
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void customerCanFetchTheActiveCheckoutAndNoContentWhenThereIsNone() throws Exception {
        when(orders.getMyActiveCheckoutDraft(any())).thenReturn(draft("AWAITING_PAYMENT"));
        mvc.perform(get("/api/me/checkout-drafts/active").with(authentication(auth("CUSTOMER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("draft-1"))
                .andExpect(jsonPath("$.shopName").value("Sample Shop"));

        when(orders.getMyActiveCheckoutDraft(any())).thenReturn(null);
        mvc.perform(get("/api/me/checkout-drafts/active").with(authentication(auth("CUSTOMER"))))
                .andExpect(status().isNoContent());
        verify(orders, org.mockito.Mockito.times(2)).getMyActiveCheckoutDraft(any());
    }

    @Test
    void staffCannotUseTheCustomerCheckoutEndpoints() throws Exception {
        for (String role : List.of("STAFF", "OWNER", "PLATFORM_ADMIN")) {
            mvc.perform(get("/api/me/checkout-drafts/active").with(authentication(auth(role))))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/api/me/checkout-drafts/draft-1/paypal-order").with(authentication(auth(role))))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/api/me/checkout-drafts/draft-1/paypal-capture").with(authentication(auth(role))))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/api/me/checkout-drafts/draft-1/paypal-sync").with(authentication(auth(role))))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/api/me/checkout-drafts/draft-1/decline").with(authentication(auth(role))))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void customerPayPalEndpointsExposeTheApprovalLink() throws Exception {
        when(orders.createMyCheckoutDraftPayPalOrder(any(), eq("draft-1"), any())).thenReturn(
                new ShopOrderService.CheckoutDraftPayPalResult(draft("PAYMENT_PENDING"), "PP-1",
                        "https://sandbox.paypal.example/approve"));

        mvc.perform(post("/api/me/checkout-drafts/draft-1/paypal-order").with(authentication(auth("CUSTOMER")))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paypalOrderId").value("PP-1"))
                .andExpect(jsonPath("$.approvalUrl").value("https://sandbox.paypal.example/approve"))
                .andExpect(jsonPath("$.paymentLinkUrl").value("https://sandbox.paypal.example/approve"));
    }

    @Test
    void customerCanReadTheirDraftByIdAndSeeTheFinalOrderId() throws Exception {
        when(orders.getMyCheckoutDraft(any(), eq("draft-1")))
                .thenReturn(draft("COMPLETED", "order-9", "O-000009"));

        mvc.perform(get("/api/me/checkout-drafts/draft-1").with(authentication(auth("CUSTOMER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.orderId").value("order-9"))
                .andExpect(jsonPath("$.orderCode").value("O-000009"));

        for (String role : List.of("STAFF", "OWNER", "PLATFORM_ADMIN")) {
            mvc.perform(get("/api/me/checkout-drafts/draft-1").with(authentication(auth(role))))
                    .andExpect(status().isForbidden());
        }
    }

    private static ShopOrderService.CheckoutDraft draft(String status) {
        return draft(status, null, null);
    }

    private static ShopOrderService.CheckoutDraft draft(String status, String orderId, String orderCode) {
        return new ShopOrderService.CheckoutDraft("draft-1", "shop-1", "Sample Shop", status, false,
                "A Person", "customer@example.com", "svc-1", "Wash and fold", "PER_KG",
                new BigDecimal("2.35"), "kg", new BigDecimal("35.25"), BigDecimal.ZERO, List.of(),
                new BigDecimal("35.25"), "PHP", "", Instant.now().plusSeconds(900), Instant.now(),
                "Staff", null, null, null, orderId, orderCode);
    }

    private static UsernamePasswordAuthenticationToken auth(String role) {
        FirebasePrincipal principal = new FirebasePrincipal("firebase-uid", "person@example.com", "Person",
                "user-string-1", role, role.equals("STAFF") ? "shop-1" : null, "ACTIVE");
        return new UsernamePasswordAuthenticationToken(principal, null,
                List.of(new SimpleGrantedAuthority("ROLE_AUTHENTICATED"), new SimpleGrantedAuthority("ROLE_" + role)));
    }
}
