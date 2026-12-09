package com.spindletrack.welcome.service;

import com.spindletrack.security.FirebaseAdminTokenVerifier;

import com.spindletrack.common.util.FirestoreSupport;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.Map;

import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class RegistrationRateLimitService {
    private static final long ORDER_LOOKUP_WINDOW_SECONDS = 15 * 60L;
    private static final long ORDER_LOOKUP_MAX_ATTEMPTS = 5L;
    private static final long SHOP_DIRECTORY_WINDOW_SECONDS = 60L;
    private static final long SHOP_DIRECTORY_MAX_ATTEMPTS = 60L;
    private static final long INVOICE_LOOKUP_WINDOW_SECONDS = 10 * 60L;
    private static final long INVOICE_LOOKUP_MAX_ATTEMPTS = 5L;
    private static final String INVOICE_LOCK_MESSAGE = "Too many invoice attempts. Please wait 10 minutes and try again.";
    private final FirebaseAdminTokenVerifier firebase;

    public RegistrationRateLimitService(FirebaseAdminTokenVerifier firebase) {
        this.firebase = firebase;
    }

    public int recordAttempt(String remoteAddress) {
        String ipHash = hashAddress(remoteAddress);
        LocalDate todayUtc = LocalDate.now(ZoneOffset.UTC);
        Firestore db = firebase.firestore();
        DocumentReference ref = db.collection("shopRegistrationRateLimits")
                .document(ipHash + "_" + todayUtc);
        return FirestoreSupport.transact(db, tx -> {
            DocumentSnapshot current = FirestoreSupport.await(tx.get(ref));
            long count = current.exists() && current.getLong("attemptCount") != null
                    ? current.getLong("attemptCount") + 1 : 1;
            tx.set(ref, Map.of("ipHash", ipHash, "attemptDate", todayUtc.toString(),
                    "attemptCount", count, "updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp()));
            return Math.toIntExact(count);
        });
    }

    public int recordPublicOrderLookupAttempt(String remoteAddress) {
        return recordPublicOrderLookupAttempt(remoteAddress, Instant.now());
    }

    /**
     * Checks whether the IP is already rate-limited without writing.
     * Called before the lookup so that blocked IPs cannot probe even with correct data.
     */
    public void checkPublicOrderLookupLimit(String remoteAddress) {
        checkPublicOrderLookupLimit(remoteAddress, Instant.now());
    }

    public void checkPublicOrderLookupLimit(String remoteAddress, Instant now) {
        String ipHash = hashAddress(remoteAddress == null ? "unknown" : remoteAddress);
        long nowEpoch = now.getEpochSecond();
        Firestore db = firebase.firestore();
        DocumentReference ref = db.collection("shopRegistrationRateLimits").document("orderLookup_" + ipHash);
        DocumentSnapshot current = FirestoreSupport.await(ref.get());
        if (!current.exists()) return;
        Long previousStart = current.getLong("windowStartEpoch");
        Long previousCount = current.getLong("attemptCount");
        if (previousStart == null || previousCount == null) return;
        long windowStart = previousStart;
        long count = previousCount;
        // Window expired — not blocked
        if (nowEpoch < windowStart || nowEpoch - windowStart >= ORDER_LOOKUP_WINDOW_SECONDS) return;
        if (count >= ORDER_LOOKUP_MAX_ATTEMPTS) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Too many order lookup attempts. Please wait 15 minutes and try again.");
        }
    }

    /**
     * Increments the failure counter for the IP. Called only when a lookup fails.
     * May throw 429 if the increment reaches the limit.
     */
    public void recordPublicOrderLookupFailure(String remoteAddress) {
        recordPublicOrderLookupAttempt(remoteAddress, Instant.now());
    }

    /** Blocks invoice lookups for an exhausted IP or order code without writing. */
    public void checkInvoiceLookupLimit(String remoteAddress, String orderCode) {
        checkSlidingWindow("invoiceIp", remoteAddress, INVOICE_LOOKUP_WINDOW_SECONDS,
                INVOICE_LOOKUP_MAX_ATTEMPTS, INVOICE_LOCK_MESSAGE);
        checkSlidingWindow("invoiceCode", orderCode, INVOICE_LOOKUP_WINDOW_SECONDS,
                INVOICE_LOOKUP_MAX_ATTEMPTS, INVOICE_LOCK_MESSAGE);
    }

    /** Counts a failed invoice attempt against both the IP and the order code. */
    public void recordInvoiceLookupFailure(String remoteAddress, String orderCode) {
        Instant now = Instant.now();
        recordSlidingWindow(remoteAddress, "invoiceIp", INVOICE_LOOKUP_WINDOW_SECONDS,
                INVOICE_LOOKUP_MAX_ATTEMPTS, INVOICE_LOCK_MESSAGE, now);
        recordSlidingWindow(orderCode, "invoiceCode", INVOICE_LOOKUP_WINDOW_SECONDS,
                INVOICE_LOOKUP_MAX_ATTEMPTS, INVOICE_LOCK_MESSAGE, now);
    }

    private void checkSlidingWindow(String prefix, String key,
            long windowSeconds, long maxAttempts, String errorMessage) {
        String hash = hashAddress(key == null || key.isBlank() ? "unknown" : key);
        DocumentReference ref = firebase.firestore().collection("shopRegistrationRateLimits")
                .document(prefix + "_" + hash);
        DocumentSnapshot current = FirestoreSupport.await(ref.get());
        if (!current.exists()) return;
        Long previousStart = current.getLong("windowStartEpoch");
        Long previousCount = current.getLong("attemptCount");
        if (previousStart == null || previousCount == null) return;
        long now = Instant.now().getEpochSecond();
        if (now < previousStart || now - previousStart >= windowSeconds) return;
        if (previousCount >= maxAttempts) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, errorMessage);
        }
    }

    public void recordPublicShopDirectoryAttempt(String remoteAddress) {
        recordSlidingWindow(remoteAddress, "shopDirectory",
                SHOP_DIRECTORY_WINDOW_SECONDS, SHOP_DIRECTORY_MAX_ATTEMPTS,
                "Too many requests. Please slow down and try again.",
                Instant.now());
    }

    public int recordPublicOrderLookupAttempt(String remoteAddress, Instant now) {
        return recordSlidingWindow(remoteAddress, "orderLookup",
                ORDER_LOOKUP_WINDOW_SECONDS, ORDER_LOOKUP_MAX_ATTEMPTS,
                "Too many order lookup attempts. Please wait 15 minutes and try again.",
                now);
    }

    private int recordSlidingWindow(String remoteAddress, String prefix,
            long windowSeconds, long maxAttempts, String errorMessage, Instant now) {
        String ipHash = hashAddress(remoteAddress == null ? "unknown" : remoteAddress);
        long nowEpoch = now.getEpochSecond();
        Firestore db = firebase.firestore();
        DocumentReference ref = db.collection("shopRegistrationRateLimits").document(prefix + "_" + ipHash);
        return FirestoreSupport.transact(db, tx -> {
            DocumentSnapshot current = FirestoreSupport.await(tx.get(ref));
            Long previousStart = current.exists() ? current.getLong("windowStartEpoch") : null;
            Long previousCount = current.exists() ? current.getLong("attemptCount") : null;
            long windowStart = previousStart == null ? nowEpoch : previousStart;
            long count = previousCount == null ? 0L : previousCount;
            if (nowEpoch < windowStart || nowEpoch - windowStart >= windowSeconds) {
                windowStart = nowEpoch;
                count = 0L;
            }
            if (count >= maxAttempts) {
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, errorMessage);
            }
            long nextCount = count + 1L;
            tx.set(ref, Map.of("ipHash", ipHash, "windowStartEpoch", windowStart, "attemptCount", nextCount,
                    "updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp()));
            return Math.toIntExact(nextCount);
        });
    }

    public static String hashAddress(String remoteAddress) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(remoteAddress.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
    }
}
