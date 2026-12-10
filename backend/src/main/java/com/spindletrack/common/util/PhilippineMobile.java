package com.spindletrack.common.util;

import java.util.Optional;

/**
 * Normalizes Philippine mobile numbers to the local 11-digit form (09XXXXXXXXX).
 * Accepts +63/63/0 prefixes and common separators.
 */
public final class PhilippineMobile {
    private PhilippineMobile() {}

    public static Optional<String> normalize(String value) {
        String digits = value == null ? "" : value.replaceAll("\\D", "");
        if (digits.startsWith("63") && digits.length() == 12) digits = digits.substring(2);
        else if (digits.startsWith("63") && digits.length() == 11) digits = "0" + digits.substring(2);
        if (!digits.startsWith("0") && digits.length() == 10) digits = "0" + digits;
        return digits.matches("^09\\d{9}$") ? Optional.of(digits) : Optional.empty();
    }
}
