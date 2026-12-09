package com.nearu.backend.profile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class ProviderProfileServiceTest {

    private final ProviderProfileRepository repository = mock(ProviderProfileRepository.class);
    private final ProviderProfileService service = new ProviderProfileService(repository);

    @Test
    void returnsTheProfileOfAnActiveProviderWithItsRatingAndReviews() {
        var id = UUID.randomUUID();
        var ahmed = new ProviderProfile(id, "Ahmed Trabelsi", "Installation électrique.", "Ariana", 15,
                List.of("Électricité"), 4.5, 2, List.of(), null);
        var review = new PublicReview(5, "Travail propre.", "Yasmine M.", Instant.parse("2026-12-05T10:00:00Z"));
        when(repository.findActiveById(id)).thenReturn(Optional.of(ahmed));
        when(repository.findPublishedReviews(id)).thenReturn(List.of(review));

        ProviderProfile profile = service.getProfile(id.toString());

        assertThat(profile.avgRating()).isEqualTo(4.5);
        assertThat(profile.reviewCount()).isEqualTo(2);
        assertThat(profile.reviews()).containsExactly(review);
    }

    @Test
    void profileWithoutReviewHasAnEmptyListAndZeroCount() {
        var id = UUID.randomUUID();
        when(repository.findActiveById(id)).thenReturn(Optional.of(new ProviderProfile(id, "Ahmed Trabelsi", null,
                "Ariana", 15, List.of("Électricité"), 0, 0, List.of(), null)));
        when(repository.findPublishedReviews(id)).thenReturn(List.of());

        ProviderProfile profile = service.getProfile(id.toString());

        // The page shows « Aucun avis » in this case
        assertThat(profile.reviewCount()).isZero();
        assertThat(profile.reviews()).isEmpty();
    }

    @Test
    void reviewAuthorIsOnlyTheFirstNameAndTheInitial() {
        assertThat(PublicReview.shortName("Yasmine Mars")).isEqualTo("Yasmine M.");
        assertThat(PublicReview.shortName("  ali   ben salah ")).isEqualTo("ali S.");
        assertThat(PublicReview.shortName("Yasmine")).isEqualTo("Yasmine");
        assertThat(PublicReview.shortName(" ")).isEqualTo("Client NearU");
        assertThat(PublicReview.shortName(null)).isEqualTo("Client NearU");
    }

    @Test
    void answers404WhenTheProviderDoesNotExistOrIsNotActive() {
        var id = UUID.randomUUID();
        when(repository.findActiveById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getProfile(id.toString()))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void answers404WithoutQueryingWhenTheIdIsMalformed() {
        assertThatThrownBy(() -> service.getProfile("abc"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));

        verifyNoInteractions(repository);
    }
}
