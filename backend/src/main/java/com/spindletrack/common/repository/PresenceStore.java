package com.spindletrack.common.repository;

import java.util.Map;

public interface PresenceStore {
    record Entry(boolean online, Long lastSeen, String shopId) {}
    Map<String, Entry> readGroup(String group);
}
