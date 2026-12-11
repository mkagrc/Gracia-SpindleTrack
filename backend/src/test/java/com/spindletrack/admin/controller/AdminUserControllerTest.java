package com.spindletrack.admin.controller;

import com.spindletrack.admin.service.AdminUserDirectoryService;
import com.spindletrack.security.FirebaseTokenVerifier;
import com.spindletrack.security.FirebasePrincipal;

import com.spindletrack.common.repository.UserAccountRepository;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;

import com.spindletrack.security.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AdminUserController.class)
@Import(SecurityConfig.class)
class AdminUserControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean AdminUserDirectoryService users;
    @MockitoBean FirebaseTokenVerifier verifier;
    @MockitoBean UserAccountRepository accounts;

    private static UsernamePasswordAuthenticationToken auth(String role) {
        FirebasePrincipal principal = new FirebasePrincipal("uid-1", "person@example.com", "Person", "user-1", role, "shop-1", "ACTIVE");
        return new UsernamePasswordAuthenticationToken(principal, null, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
    }

    private static AdminUserDirectoryService.UserDetail detail() {
        return new AdminUserDirectoryService.UserDetail("user-1", "Ana Cruz", "ana@example.com", "09171234567",
                "12 Mabini Street", true, "OWNER", true, true,
                LocalDateTime.of(2026, 1, 2, 8, 30), LocalDateTime.of(2026, 2, 3, 9, 45),
                "Spin Laundry", true);
    }

    @Test
    void platformAdminCanListUsersWithRoleAndPageFilters() throws Exception {
        when(users.list("STAFF", 2)).thenReturn(new AdminUserDirectoryService.UserPage(List.of(), 2, 20, 0));
        mvc.perform(get("/api/admin/users").param("role", "STAFF").param("page", "2")
                .with(authentication(auth("PLATFORM_ADMIN")))).andExpect(status().isOk());
        verify(users).list("STAFF", 2);
    }

    @Test
    void platformAdminCanOpenAUserDetailWithoutSecretsOrCoordinates() throws Exception {
        when(users.detail("user-1")).thenReturn(detail());
        mvc.perform(get("/api/admin/users/user-1").with(authentication(auth("PLATFORM_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Ana Cruz"))
                .andExpect(jsonPath("$.email").value("ana@example.com"))
                .andExpect(jsonPath("$.mobileNumber").value("09171234567"))
                .andExpect(jsonPath("$.address").value("12 Mabini Street"))
                .andExpect(jsonPath("$.hasMapPin").value(true))
                .andExpect(jsonPath("$.role").value("OWNER"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.emailVerified").value(true))
                .andExpect(jsonPath("$.shopName").value("Spin Laundry"))
                .andExpect(jsonPath("$.deletionRequested").value(true))
                .andExpect(jsonPath("$.latitude").doesNotExist())
                .andExpect(jsonPath("$.longitude").doesNotExist())
                .andExpect(jsonPath("$.firebaseUid").doesNotExist())
                .andExpect(jsonPath("$.normalizedEmail").doesNotExist())
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.token").doesNotExist());
        verify(users).detail("user-1");
    }

    @Test
    void ownerStaffAndCustomerCannotCallAdminUsersEndpoint() throws Exception {
        for (String role : List.of("OWNER", "STAFF", "CUSTOMER")) {
            mvc.perform(get("/api/admin/users").with(authentication(auth(role)))).andExpect(status().isForbidden());
            mvc.perform(get("/api/admin/users/user-1").with(authentication(auth(role)))).andExpect(status().isForbidden());
        }
    }
}
