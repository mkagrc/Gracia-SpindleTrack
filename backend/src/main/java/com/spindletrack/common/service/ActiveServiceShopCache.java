package com.spindletrack.common.service;

import java.time.Duration;
import java.util.HashSet;
import java.util.Set;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.stereotype.Component;

/** Short-lived index of shop IDs that have at least one active service. */
@Component
public class ActiveServiceShopCache {
    public static final Duration TTL = Duration.ofMinutes(3);
    private static final String KEY = "activeServiceShopIds";
    private final Cache<String, Set<String>> cache = Caffeine.newBuilder()
            .maximumSize(1)
            .expireAfterWrite(TTL)
            .build();

    public Set<String> get() {
        return cache.getIfPresent(KEY);
    }

    public void put(Set<String> shopIds) {
        cache.put(KEY, Set.copyOf(new HashSet<>(shopIds)));
    }

    public void invalidate() {
        cache.invalidate(KEY);
    }
}
