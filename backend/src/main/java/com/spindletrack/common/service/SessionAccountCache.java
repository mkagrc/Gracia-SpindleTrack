package com.spindletrack.common.service;

import com.spindletrack.common.model.UserAccount;

import java.time.Duration;
import java.util.Optional;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.stereotype.Component;

/**
 * Short-lived per-user account cache so the auth filter does not read the
 * identity lookup, user, and shop documents on every authenticated request.
 * Entries are keyed by Firebase UID and must be invalidated by any write that
 * changes a user's role, shop assignment, active flag, or shop status.
 */
@Component
public class SessionAccountCache {
    public static final Duration TTL = Duration.ofSeconds(60);

    private final Cache<String, Optional<UserAccount>> cache = Caffeine.newBuilder()
            .maximumSize(10_000)
            .expireAfterWrite(TTL)
            .build();

    public Optional<UserAccount> get(String firebaseUid) {
        return firebaseUid == null || firebaseUid.isBlank() ? null : cache.getIfPresent(firebaseUid);
    }

    public void put(String firebaseUid, Optional<UserAccount> account) {
        if (firebaseUid != null && !firebaseUid.isBlank()) cache.put(firebaseUid, account);
    }

    public void invalidate(String firebaseUid) {
        if (firebaseUid != null && !firebaseUid.isBlank()) cache.invalidate(firebaseUid);
    }

    public void invalidateAll() {
        cache.invalidateAll();
    }
}
