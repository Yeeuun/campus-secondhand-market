package com.campusmarket.m01auth.mail;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** Domain admission only: passing this check does not prove mailbox ownership. */
public final class CampusEmailPolicy {
    private final Set<String> allowedDomains;

    public CampusEmailPolicy(String configuredDomains) {
        if (configuredDomains == null || configuredDomains.isBlank()) {
            throw new IllegalArgumentException("Campus email domains must be configured");
        }
        allowedDomains = Arrays.stream(configuredDomains.split(",", -1))
                .map(String::trim)
                .map(value -> value.toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
        if (allowedDomains.stream().anyMatch(value ->
                !value.matches("[a-z0-9]+(?:[.-][a-z0-9]+)*\\.[a-z]{2,}"))) {
            throw new IllegalArgumentException("Invalid campus email domain configuration");
        }
    }

    public boolean allows(String email) {
        if (email == null || email.length() > 254 || !email.equals(email.trim())) {
            return false;
        }
        int separator = email.indexOf('@');
        if (separator < 1 || separator != email.lastIndexOf('@')) {
            return false;
        }
        String local = email.substring(0, separator);
        // Reject display names, whitespace and malformed dot-atoms; do not invent a student-ID length.
        if (local.length() > 64 || local.startsWith(".") || local.endsWith(".")
                || local.contains("..")
                || !local.matches("[A-Za-z0-9!#$%&'*+/=?^_`{|}~.-]+")) {
            return false;
        }
        String domain = email.substring(separator + 1).toLowerCase(Locale.ROOT);
        return allowedDomains.contains(domain);
    }
}
