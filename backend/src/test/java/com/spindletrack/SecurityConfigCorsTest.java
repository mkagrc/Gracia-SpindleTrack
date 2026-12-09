package com.spindletrack;

import com.spindletrack.security.SecurityConfig;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

class SecurityConfigCorsTest {

    private final SecurityConfig config = new SecurityConfig();

    @Test
    void configuredOriginIsAllowedAndUnlistedOriginIsRejected() {
        CorsConfigurationSource source = config.corsConfigurationSource("https://shop.example.test, https://admin.example.test");
        CorsConfiguration cors = source.getCorsConfiguration(new MockHttpServletRequest("GET", "/api/shops/orders"));

        assertNotNull(cors);
        assertEquals("https://shop.example.test", cors.checkOrigin("https://shop.example.test"));
        assertEquals("https://admin.example.test", cors.checkOrigin("https://admin.example.test"));
        assertNull(cors.checkOrigin("https://unlisted.example.test"));
        assertFalse(cors.getAllowedOrigins().contains("http://192.168.1.5:5173"));
    }

    @Test
    void blankConfigurationFallsBackToLocalOriginsOnly() {
        CorsConfigurationSource source = config.corsConfigurationSource(" ");
        CorsConfiguration cors = source.getCorsConfiguration(new MockHttpServletRequest("GET", "/api/health"));

        assertNotNull(cors);
        assertEquals(List.of("http://localhost:5173", "http://127.0.0.1:5173"), cors.getAllowedOrigins());
        assertNull(cors.checkOrigin("https://recorder-symposium-diffs-bet.trycloudflare.com"));
    }
}
