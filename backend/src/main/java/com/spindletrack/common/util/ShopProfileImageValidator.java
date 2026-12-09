package com.spindletrack.common.util;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/**
 * Validates a shop profile image upload.
 * Accepted formats: JPEG, PNG, WebP — detected by magic bytes, not by extension or Content-Type.
 * Maximum size: 2 MB.
 */
@Component
public class ShopProfileImageValidator {

    public static final long MAX_IMAGE_SIZE_BYTES = 2L * 1024L * 1024L;

    private static final byte[] PNG_SIGNATURE = {
            (byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a
    };
    // WebP: "RIFF" at bytes 0-3 and "WEBP" at bytes 8-11
    private static final byte[] RIFF = { 0x52, 0x49, 0x46, 0x46 }; // "RIFF"
    private static final byte[] WEBP = { 0x57, 0x45, 0x42, 0x50 }; // "WEBP"

    public enum ImageType {
        JPEG("image/jpeg", ".jpg"),
        PNG("image/png", ".png"),
        WEBP("image/webp", ".webp");

        private final String contentType;
        private final String extension;

        ImageType(String contentType, String extension) {
            this.contentType = contentType;
            this.extension = extension;
        }

        public String contentType() { return contentType; }
        public String extension()   { return extension; }
    }

    public record ValidatedImage(MultipartFile file, ImageType type, long sizeBytes) {}

    public ValidatedImage validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw badRequest("A shop profile image must contain an image file.");
        }
        long size = file.getSize();
        if (size > MAX_IMAGE_SIZE_BYTES) {
            throw badRequest("The shop profile image must be 2 MB or smaller.");
        }

        // Read enough bytes for the widest signature: WebP needs 12 bytes
        byte[] header;
        try (InputStream input = file.getInputStream()) {
            header = input.readNBytes(12);
        } catch (IOException exception) {
            throw badRequest("The uploaded image could not be read.");
        }

        ImageType type = detect(header);
        if (type == null) {
            throw badRequest("Only JPG, PNG, or WebP images are accepted; file content did not match any supported format.");
        }
        return new ValidatedImage(file, type, size);
    }

    private static ImageType detect(byte[] header) {
        // PNG: 8-byte signature
        if (header.length >= 8
                && Arrays.equals(Arrays.copyOf(header, 8), PNG_SIGNATURE)) {
            return ImageType.PNG;
        }
        // JPEG: starts with FF D8 FF
        if (header.length >= 3
                && (header[0] & 0xff) == 0xff
                && (header[1] & 0xff) == 0xd8
                && (header[2] & 0xff) == 0xff) {
            return ImageType.JPEG;
        }
        // WebP: "RIFF????WEBP"
        if (header.length >= 12
                && Arrays.equals(Arrays.copyOf(header, 4), RIFF)
                && Arrays.equals(Arrays.copyOfRange(header, 8, 12), WEBP)) {
            return ImageType.WEBP;
        }
        return null;
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
