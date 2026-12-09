package com.spindletrack.owner.service;

import com.spindletrack.security.FirebaseAdminTokenVerifier;

import com.spindletrack.common.util.ShopProfileImageValidator;
import com.spindletrack.common.exception.FileStorageConfigurationException;
import com.spindletrack.common.service.FileStorageService;
import com.spindletrack.common.util.FirestoreSupport;
import com.spindletrack.common.dto.ShopDocumentDownload;
import com.spindletrack.common.service.NominatimReverseGeocoder;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OwnerShopService {
    /** Firestore field name for the stored filename of the profile image. */
    public static final String PROFILE_IMAGE_FILENAME_FIELD = "profileImageFilename";

    private final FirebaseAdminTokenVerifier firebase;
    private final FileStorageService fileStorage;
    private final ShopProfileImageValidator imageValidator;
    private final NominatimReverseGeocoder geocoder;

    public OwnerShopService(FirebaseAdminTokenVerifier firebase,
            FileStorageService fileStorage,
            ShopProfileImageValidator imageValidator,
            NominatimReverseGeocoder geocoder) {
        this.firebase = firebase;
        this.fileStorage = fileStorage;
        this.imageValidator = imageValidator;
        this.geocoder = geocoder;
    }

    /**
     * Full shop profile including the profile image URL.
     * profileImageUrl is non-null only when a profile image has been uploaded;
     * it points to the authenticated serve endpoint, not a public URL.
     */
    /** One weekly opening-hours row. day: 0 = Monday … 6 = Sunday. */
    public record OpenHoursEntry(
            @Min(value = 0, message = "Day must be between 0 and 6.")
            @Max(value = 6, message = "Day must be between 0 and 6.")
            Integer day,
            Boolean closed,
            @Pattern(regexp = "([01]\\d|2[0-3]):[0-5]\\d", message = "Open time must be HH:mm.")
            String open,
            @Pattern(regexp = "([01]\\d|2[0-3]):[0-5]\\d", message = "Close time must be HH:mm.")
            String close) {}

    public record ShopProfile(
            String id,
            String name,
            String address,
            String contactNumber,
            String status,
            Double latitude,
            Double longitude,
            String municipality,
            String province,
            String profileImageUrl,
            List<OpenHoursEntry> openHours) {

        /** Backward-compatible compact constructor used by existing tests. */
        public ShopProfile(String id, String name, String address, String contactNumber, String status,
                Double latitude, Double longitude) {
            this(id, name, address, contactNumber, status, latitude, longitude, null, null, null, null);
        }

        /** Compact constructor with municipality/province but no image (used by old code). */
        public ShopProfile(String id, String name, String address, String contactNumber, String status,
                Double latitude, Double longitude, String municipality, String province) {
            this(id, name, address, contactNumber, status, latitude, longitude, municipality, province, null, null);
        }
    }

    public record UpdateRequest(
            @NotBlank @Size(max = 160) String name,
            @NotBlank @Size(max = 500) String address,
            @NotBlank @Size(min = 7, max = 32) String contactNumber,
            @DecimalMin(value = "-90.0", message = "Latitude must be between -90 and 90.")
            @DecimalMax(value =  "90.0", message = "Latitude must be between -90 and 90.")
            Double latitude,
            @DecimalMin(value = "-180.0", message = "Longitude must be between -180 and 180.")
            @DecimalMax(value =  "180.0", message = "Longitude must be between -180 and 180.")
            Double longitude,
            @Size(max = 160) String municipality,
            @Size(max = 160) String province,
            @Size(max = 7, message = "Provide at most one row per weekday.")
            List<OpenHoursEntry> openHours) {
        public UpdateRequest(String name, String address, String contactNumber, Double latitude, Double longitude) {
            this(name, address, contactNumber, latitude, longitude, null, null, null);
        }

        public UpdateRequest(String name, String address, String contactNumber, Double latitude, Double longitude,
                String municipality, String province) {
            this(name, address, contactNumber, latitude, longitude, municipality, province, null);
        }
    }

    // ── Profile image endpoint URL ────────────────────────────────────────────

    /**
     * Returns the URL that clients use to fetch the profile image, or null if no image is stored.
     * The URL is a backend-served endpoint, not a direct storage path.
     */
    public static String profileImageUrl(DocumentSnapshot shop) {
        String filename = shop.getString(PROFILE_IMAGE_FILENAME_FIELD);
        if (filename == null || filename.isBlank()) return null;
        String url = "/api/shops/profile-image/" + shop.getId();
        com.google.cloud.Timestamp updatedAt = shop.getTimestamp("updatedAt");
        return updatedAt == null ? url : url + "?v=" + updatedAt.toDate().getTime();
    }

    // ── CRUD ─────────────────────────────────────────────────────────────────

    public ShopProfile getMine(String shopId) {
        String id = requireShopId(shopId);
        DocumentSnapshot shop = FirestoreSupport.await(firebase.firestore().collection("shops").document(id).get());
        if (!shop.exists()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Shop was not found.");
        requireActive(shop.getString("status"));
        return profile(shop);
    }

    public ShopProfile updateMine(String shopId, UpdateRequest request) {
        String id = requireShopId(shopId);
        Double latitude = request.latitude();
        Double longitude = request.longitude();
        if (latitude == null && longitude == null) {
            // No pin was set: try to resolve the typed address once. A failed
            // lookup is logged and never blocks the save.
            NominatimReverseGeocoder.ForwardResult resolved = geocoder.search(
                    String.join(", ", java.util.stream.Stream.of(
                            request.address(), request.municipality(), request.province())
                            .filter(OwnerShopService::hasText)
                            .toList()));
            if (resolved != null && resolved.found()) {
                latitude = resolved.latitude();
                longitude = resolved.longitude();
            }
        }
        validateCoordinates(latitude, longitude);
        validatePhilippinesCoordinates(latitude, longitude);
        List<Map<String, Object>> openHours = validateOpenHours(request.openHours());
        Firestore db = firebase.firestore();
        DocumentReference shopRef = db.collection("shops").document(id);
        final Double storedLatitude = latitude;
        final Double storedLongitude = longitude;
        FirestoreSupport.transact(db, tx -> {
            DocumentSnapshot shop = FirestoreSupport.await(tx.get(shopRef));
            if (!shop.exists()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Shop was not found.");
            requireActive(shop.getString("status"));
            Map<String, Object> fields = new HashMap<>();
            fields.put("name", request.name().trim());
            fields.put("address", request.address().trim());
            fields.put("contactNumber", request.contactNumber().trim());
            fields.put("latitude",  storedLatitude);
            fields.put("longitude", storedLongitude);
            fields.put("municipality", normalizeOptionalText(request.municipality()));
            fields.put("province", normalizeOptionalText(request.province()));
            if (openHours != null) {
                fields.put("openHours", openHours);
            }
            fields.put("updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            tx.update(shopRef, fields);
            return null;
        });
        return getMine(id);
    }

    // ── Profile image ─────────────────────────────────────────────────────────

    /**
     * Uploads (or replaces) the profile image for the owner's shop.
     * Returns the updated ShopProfile including the new profileImageUrl.
     */
    public ShopProfile uploadProfileImage(String shopId, MultipartFile file) {
        String id = requireShopId(shopId);
        ShopProfileImageValidator.ValidatedImage validated = imageValidator.validate(file);

        Firestore db = firebase.firestore();
        DocumentReference shopRef = db.collection("shops").document(id);
        DocumentSnapshot shop = FirestoreSupport.await(shopRef.get());
        if (!shop.exists()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Shop was not found.");
        requireActive(shop.getString("status"));

        // Store new image file
        String newFilename;
        try (InputStream input = validated.file().getInputStream()) {
            newFilename = fileStorage.store(input, validated.type().extension());
        } catch (FileStorageConfigurationException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "File storage is not configured. Set FILE_STORAGE_PATH to an absolute folder outside the repository.");
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "The profile image could not be stored.");
        }

        // Atomically swap the filename in Firestore
        String oldFilename = shop.getString(PROFILE_IMAGE_FILENAME_FIELD);
        FirestoreSupport.transact(db, tx -> {
            DocumentSnapshot current = FirestoreSupport.await(tx.get(shopRef));
            if (!current.exists()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Shop was not found.");
            requireActive(current.getString("status"));
            tx.update(shopRef, Map.of(
                    PROFILE_IMAGE_FILENAME_FIELD, newFilename,
                    "updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp()));
            return null;
        });

        // Delete the old file after the transaction commits (best effort)
        deleteQuietly(oldFilename);
        return getMine(id);
    }

    /**
     * Deletes the profile image for the owner's shop.
     * Returns the updated ShopProfile (profileImageUrl will be null).
     */
    public ShopProfile removeProfileImage(String shopId) {
        String id = requireShopId(shopId);
        Firestore db = firebase.firestore();
        DocumentReference shopRef = db.collection("shops").document(id);
        DocumentSnapshot shop = FirestoreSupport.await(shopRef.get());
        if (!shop.exists()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Shop was not found.");
        requireActive(shop.getString("status"));

        String oldFilename = shop.getString(PROFILE_IMAGE_FILENAME_FIELD);
        if (oldFilename == null || oldFilename.isBlank()) {
            // No image to remove — just return the current profile
            return getMine(id);
        }

        FirestoreSupport.transact(db, tx -> {
            DocumentSnapshot current = FirestoreSupport.await(tx.get(shopRef));
            if (!current.exists()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Shop was not found.");
            requireActive(current.getString("status"));
            tx.update(shopRef, Map.of(
                    PROFILE_IMAGE_FILENAME_FIELD, com.google.cloud.firestore.FieldValue.delete(),
                    "updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp()));
            return null;
        });
        deleteQuietly(oldFilename);
        return getMine(id);
    }

    /**
     * Opens the stored profile image stream for serving. Throws 404 if none is stored.
     * Access control (who may call this) is enforced by the controller layer.
     */
    public ShopDocumentDownload openProfileImage(String shopId) {
        String id = requireShopId(shopId);
        DocumentSnapshot shop = FirestoreSupport.await(firebase.firestore().collection("shops").document(id).get());
        if (!shop.exists()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Shop was not found.");
        String filename = shop.getString(PROFILE_IMAGE_FILENAME_FIELD);
        if (filename == null || filename.isBlank()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "This shop has no profile image.");
        }
        // Determine content type from extension
        String ext = filename.substring(filename.lastIndexOf('.')).toLowerCase();
        String contentType = switch (ext) {
            case ".jpg" -> "image/jpeg";
            case ".png" -> "image/png";
            case ".webp" -> "image/webp";
            default -> "application/octet-stream";
        };
        try {
            InputStream stream = fileStorage.open(filename);
            return new ShopDocumentDownload(stream, filename, contentType, 0L);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "The shop profile image is unavailable.");
        }
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    public static void validateCoordinates(Double lat, Double lng) {
        if ((lat == null) != (lng == null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Latitude and longitude must both be provided or both omitted.");
        }
        if (lat != null && (lat < -90.0 || lat > 90.0)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Latitude must be between -90 and 90.");
        }
        if (lng != null && (lng < -180.0 || lng > 180.0)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Longitude must be between -180 and 180.");
        }
    }

    /** Shop pins must sit inside the Philippines so the public map never plots stray shops. */
    public static void validatePhilippinesCoordinates(Double lat, Double lng) {
        if (lat == null) return;
        if (lat >= 4.5 && lat <= 21.5 && lng >= 116.0 && lng <= 127.0) return;
        boolean swapped = lng >= 4.5 && lng <= 21.5 && lat >= 116.0 && lat <= 127.0;
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, swapped
                ? "Latitude and longitude look swapped. Latitude must be between 4.5 and 21.5, longitude between 116 and 127."
                : "Shop coordinates must be inside the Philippines (latitude 4.5 to 21.5, longitude 116 to 127).");
    }

    /**
     * Validates weekly open hours and converts them to Firestore-friendly maps.
     * Returns null when the caller omitted the field so existing values are preserved.
     */
    public static List<Map<String, Object>> validateOpenHours(List<OpenHoursEntry> entries) {
        if (entries == null) return null;
        List<Map<String, Object>> rows = new ArrayList<>();
        Set<Integer> seenDays = new HashSet<>();
        for (OpenHoursEntry entry : entries) {
            if (entry == null) continue;
            Integer day = entry.day();
            if (day == null || day < 0 || day > 6) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Open hours day must be between 0 and 6.");
            }
            if (!seenDays.add(day)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Open hours contain more than one row for the same day.");
            }
            boolean closed = Boolean.TRUE.equals(entry.closed());
            String open = entry.open();
            String close = entry.close();
            if (!closed) {
                if (open == null || close == null) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Open and close times are required for open days.");
                }
                if (close.compareTo(open) <= 0) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Close time must be after open time.");
                }
            }
            Map<String, Object> row = new HashMap<>();
            row.put("day", day);
            row.put("closed", closed);
            row.put("open", open);
            row.put("close", close);
            rows.add(row);
        }
        rows.sort(java.util.Comparator.comparing(row -> (Integer) row.get("day")));
        return rows;
    }

    /** Reads the stored weekly schedule; returns an empty list when none is set. */
    public static List<OpenHoursEntry> openHours(DocumentSnapshot shop) {
        Object raw = shop.get("openHours");
        if (!(raw instanceof List<?> list) || list.isEmpty()) return List.of();
        List<OpenHoursEntry> entries = new ArrayList<>();
        for (Object item : list) {
            if (!(item instanceof Map<?, ?> row)) continue;
            Object dayValue = row.get("day");
            Integer day = dayValue instanceof Number number ? number.intValue() : null;
            Object closedValue = row.get("closed");
            boolean closed = Boolean.TRUE.equals(closedValue);
            Object openValue = row.get("open");
            Object closeValue = row.get("close");
            entries.add(new OpenHoursEntry(day, closed,
                    openValue instanceof String text ? text : null,
                    closeValue instanceof String text ? text : null));
        }
        entries.sort(java.util.Comparator.comparing(
                entry -> entry.day() == null ? Integer.MAX_VALUE : entry.day()));
        return List.copyOf(entries);
    }

    private static String requireShopId(String shopId) {
        if (shopId == null || shopId.isBlank())
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This owner account is not linked to a shop.");
        return shopId;
    }

    private static void requireActive(String status) {
        if (!"ACTIVE".equals(status))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Shop profile editing is available only while the shop is ACTIVE.");
    }

    public static ShopProfile profile(DocumentSnapshot shop) {
        return new ShopProfile(
                shop.getId(),
                shop.getString("name"),
                shop.getString("address"),
                shop.getString("contactNumber"),
                shop.getString("status"),
                shop.getDouble("latitude"),
                shop.getDouble("longitude"),
                shop.getString("municipality"),
                shop.getString("province"),
                profileImageUrl(shop),
                openHours(shop));
    }

    public static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    public static String normalizeOptionalText(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private void deleteQuietly(String filename) {
        if (filename == null || filename.isBlank()) return;
        try { fileStorage.delete(filename); } catch (IOException ignored) { }
    }
}
