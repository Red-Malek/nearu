package com.nearu.backend.profile;

import java.util.List;
import java.util.UUID;

/**
 * Public profile of a provider: name, métiers, zone d'intervention and description (US05 criterion 1),
 * plus the average rating and the published reviews (US14).
 *
 * @param avgRating   average of the published reviews, one decimal (0 when there is no review)
 * @param reviewCount number of published reviews
 * @param reviews     published reviews, newest first
 * @param photoUrl    profile photo (US20), or null
 */
public record ProviderProfile(
        UUID id,
        String name,
        String bio,
        String city,
        int serviceRadiusKm,
        List<String> services,
        double avgRating,
        int reviewCount,
        List<PublicReview> reviews,
        String photoUrl) {

    public ProviderProfile withReviews(List<PublicReview> newReviews) {
        return new ProviderProfile(id, name, bio, city, serviceRadiusKm, services, avgRating, reviewCount,
                List.copyOf(newReviews), photoUrl);
    }
}
