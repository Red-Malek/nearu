package com.nearu.backend.profile;

import java.time.Instant;

/**
 * A published review shown on the public profile (US14).
 * The author is only a short name ("Yasmine M."): the full name and the email of the customer are never public.
 */
public record PublicReview(int rating, String comment, String author, Instant createdAt) {

    /** "Yasmine Mars" → "Yasmine M." ; "Yasmine" → "Yasmine" ; empty → "Client NearU". */
    public static String shortName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "Client NearU";
        }
        String[] parts = fullName.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0];
        }
        return parts[0] + " " + Character.toUpperCase(parts[parts.length - 1].charAt(0)) + ".";
    }
}
