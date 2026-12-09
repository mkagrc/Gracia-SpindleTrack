package com.spindletrack.common.service;

import com.spindletrack.owner.service.OwnerShopService;
import com.spindletrack.welcome.service.PublicShopDirectoryService;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * Reverse geocodes latitude/longitude to municipality and province using Nominatim.
 * Results are cached by truncated coordinates (1 decimal place) with a 24-hour TTL.
 * The caller's precise coordinates are never stored; only truncated keys are cached.
 */
@Service
public class NominatimReverseGeocoder {

    private static final Logger log = LoggerFactory.getLogger(NominatimReverseGeocoder.class);
    private static final Duration CACHE_TTL = Duration.ofHours(24);

    @Value("${spindletrack.nominatim.user-agent:SpindleTrack/1.0 (contact: admin@spindletrack.app)}")
    private String userAgent;

    private final RestClient restClient;
    private final Map<String, CachedResult> cache = new ConcurrentHashMap<>();
    private final Map<String, CachedForwardResult> forwardCache = new ConcurrentHashMap<>();

    /** Nominatim's usage policy allows at most one request per second. */
    private final Object forwardThrottle = new Object();
    private Instant lastForwardRequest = Instant.EPOCH;

    public NominatimReverseGeocoder() {
        this.restClient = RestClient.builder()
                .baseUrl("https://nominatim.openstreetmap.org")
                .build();
    }

    public record GeocodeResult(String municipality, String province) {}

    /** Forward geocode hit: coordinates resolved from a free-text address (may be empty). */
    public record ForwardResult(Double latitude, Double longitude, String displayName) {
        public boolean found() { return latitude != null && longitude != null; }
        static final ForwardResult EMPTY = new ForwardResult(null, null, null);
    }

    private record CachedResult(GeocodeResult result, Instant expiresAt) {
        boolean isExpired() { return Instant.now().isAfter(expiresAt); }
    }

    private record CachedForwardResult(ForwardResult result, Instant expiresAt) {
        boolean isExpired() { return Instant.now().isAfter(expiresAt); }
    }

    /**
     * Resolves a lat/lng to municipality and province.
     * Returns null municipality/province fields on failure (graceful degradation).
     * Never logs the precise coordinates.
     */
    public GeocodeResult resolve(double lat, double lng) {
        OwnerShopService.validateCoordinates(lat, lng);
        String key = String.format("%.1f,%.1f", lat, lng);
        CachedResult cached = cache.get(key);
        if (cached != null && !cached.isExpired()) {
            return cached.result();
        }
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> response = restClient.get()
                    .uri("/reverse?format=json&lat={lat}&lon={lng}&zoom=10", lat, lng)
                    .header("User-Agent", userAgent)
                    .retrieve()
                    .body(Map.class);
            if (response == null) {
                return cacheAndReturn(key, new GeocodeResult(null, null));
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> address = (Map<String, Object>) response.get("address");
            if (address == null) {
                return cacheAndReturn(key, new GeocodeResult(null, null));
            }
            String municipality = PublicShopDirectoryService.normalizeMunicipality(firstNonNull(
                    asNonBlankString(address.get("city")),
                    asNonBlankString(address.get("town")),
                    asNonBlankString(address.get("municipality")),
                    asNonBlankString(address.get("county"))));
            String province = asNonBlankString(address.get("state"));
            return cacheAndReturn(key, new GeocodeResult(municipality, province));
        } catch (Exception e) {
            log.warn("Nominatim reverse geocode failed: {}", e.getMessage());
            return new GeocodeResult(null, null);
        }
    }

    /**
     * Forward geocodes a free-text Philippine address to coordinates.
     * Cached for 24 hours; requests are throttled to one per second.
     * Returns an empty result on any failure (never throws).
     */
    public ForwardResult search(String query) {
        String trimmed = query == null ? "" : query.trim().replaceAll("\\s+", " ");
        if (trimmed.length() < 4) return ForwardResult.EMPTY;
        String key = trimmed.toLowerCase();
        CachedForwardResult cached = forwardCache.get(key);
        if (cached != null && !cached.isExpired()) {
            return cached.result();
        }
        throttleForwardRequests();
        try {
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> response = restClient.get()
                    .uri("/search?format=jsonv2&limit=1&countrycodes=ph&q={q}", trimmed)
                    .header("User-Agent", userAgent)
                    .retrieve()
                    .body(List.class);
            if (response == null || response.isEmpty()) {
                return cacheForward(key, ForwardResult.EMPTY);
            }
            Map<String, Object> hit = response.get(0);
            Double lat = parseCoordinate(hit.get("lat"));
            Double lng = parseCoordinate(hit.get("lon"));
            if (lat == null || lng == null || !insidePhilippines(lat, lng)) {
                return cacheForward(key, ForwardResult.EMPTY);
            }
            return cacheForward(key, new ForwardResult(lat, lng, asNonBlankString(hit.get("display_name"))));
        } catch (Exception e) {
            log.warn("Nominatim forward geocode failed: {}", e.getMessage());
            return ForwardResult.EMPTY;
        }
    }

    private void throttleForwardRequests() {
        synchronized (forwardThrottle) {
            long waitMs = 1000L - Duration.between(lastForwardRequest, Instant.now()).toMillis();
            if (waitMs > 0) {
                try {
                    forwardThrottle.wait(waitMs);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            lastForwardRequest = Instant.now();
        }
    }

    private ForwardResult cacheForward(String key, ForwardResult result) {
        forwardCache.put(key, new CachedForwardResult(result, Instant.now().plus(CACHE_TTL)));
        return result;
    }

    private static Double parseCoordinate(Object value) {
        if (value instanceof Number number) return number.doubleValue();
        if (value instanceof String text) {
            try {
                return Double.parseDouble(text.trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private static boolean insidePhilippines(double lat, double lng) {
        return lat >= 4.5 && lat <= 21.5 && lng >= 116.0 && lng <= 127.0;
    }

    private GeocodeResult cacheAndReturn(String key, GeocodeResult result) {
        cache.put(key, new CachedResult(result, Instant.now().plus(CACHE_TTL)));
        return result;
    }

    private static String asNonBlankString(Object value) {
        if (!(value instanceof String text)) return null;
        String trimmed = text.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    @SafeVarargs
    private static <T> T firstNonNull(T... values) {
        for (T v : values) if (v != null) return v;
        return null;
    }
}
