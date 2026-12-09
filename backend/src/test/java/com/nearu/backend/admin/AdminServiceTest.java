package com.nearu.backend.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.nearu.backend.admin.AdminRepository.CategoryRow;
import com.nearu.backend.common.error.ApiException;
import com.nearu.backend.review.ReviewRepository;

@ExtendWith(MockitoExtension.class)
class AdminServiceTest {

    private static final UUID ADMIN = UUID.randomUUID();
    private static final UUID CATEGORY = UUID.randomUUID();
    private static final UUID REVIEW = UUID.randomUUID();
    private static final UUID PROFESSIONAL = UUID.randomUUID();

    @Mock
    private AdminRepository repository;

    @Mock
    private ReviewRepository reviewRepository;

    @InjectMocks
    private AdminService service;

    @Test
    void slugFollowsTheSeededStyle() {
        assertThat(AdminService.slugOf("Électricité générale")).isEqualTo("electricite-generale");
        assertThat(AdminService.slugOf("  Pose de carrelage !  ")).isEqualTo("pose-de-carrelage");
    }

    @Test
    void adminCreatesACategory() {
        when(repository.categoryExists("Carrelage", "carrelage", null)).thenReturn(false);
        when(repository.insertCategory("carrelage", "Carrelage")).thenReturn(CATEGORY);
        when(repository.findCategory(CATEGORY))
            .thenReturn(Optional.of(new CategoryRow(CATEGORY, "carrelage", "Carrelage", 17, true)));

        var created = service.createCategory(ADMIN, "  Carrelage ");

        assertThat(created.name()).isEqualTo("Carrelage");
        assertThat(created.active()).isTrue();
        verify(repository).audit(ADMIN, "CATEGORY_CREATED", "service_category", CATEGORY);
    }

    @Test
    void duplicateOrInvalidCategoryNameIsRefused() {
        when(repository.categoryExists("Plomberie", "plomberie", null)).thenReturn(true);

        assertError(() -> service.createCategory(ADMIN, "Plomberie"), HttpStatus.CONFLICT);
        assertError(() -> service.createCategory(ADMIN, " "), HttpStatus.BAD_REQUEST);
        assertError(() -> service.createCategory(ADMIN, "!!"), HttpStatus.BAD_REQUEST);
        assertError(() -> service.createCategory(ADMIN, "x".repeat(61)), HttpStatus.BAD_REQUEST);
        verify(repository, never()).insertCategory(anyString(), anyString());
    }

    @Test
    void adminDeactivatesACategory() {
        when(repository.findCategory(CATEGORY))
            .thenReturn(Optional.of(new CategoryRow(CATEGORY, "peinture", "Peinture", 5, true)))
            .thenReturn(Optional.of(new CategoryRow(CATEGORY, "peinture", "Peinture", 5, false)));

        var updated = service.updateCategory(ADMIN, CATEGORY, null, false);

        assertThat(updated.active()).isFalse();
        verify(repository).setCategoryActive(CATEGORY, false);
        verify(repository, never()).renameCategory(any(), anyString());
    }

    @Test
    void unknownCategoryGivesNotFound() {
        when(repository.findCategory(CATEGORY)).thenReturn(Optional.empty());

        assertError(() -> service.updateCategory(ADMIN, CATEGORY, "Peinture", null), HttpStatus.NOT_FOUND);
        verify(repository, never()).setCategoryActive(any(), anyBoolean());
    }

    @Test
    void hidingAReviewRecomputesTheProviderAverage() {
        when(repository.findReviewProfessional(REVIEW)).thenReturn(Optional.of(PROFESSIONAL));

        service.setReviewHidden(ADMIN, REVIEW, true);

        verify(repository).setReviewStatus(REVIEW, "HIDDEN");
        verify(reviewRepository).refreshProviderRating(PROFESSIONAL);
        verify(repository).audit(ADMIN, "REVIEW_HIDDEN", "review", REVIEW);
    }

    @Test
    void unknownReviewGivesNotFound() {
        when(repository.findReviewProfessional(REVIEW)).thenReturn(Optional.empty());

        assertError(() -> service.setReviewHidden(ADMIN, REVIEW, true), HttpStatus.NOT_FOUND);
        verify(repository, never()).setReviewStatus(any(), anyString());
        verify(reviewRepository, never()).refreshProviderRating(any());
    }

    @Test
    void renameToANameUsedElsewhereIsRefused() {
        when(repository.findCategory(CATEGORY))
            .thenReturn(Optional.of(new CategoryRow(CATEGORY, "peinture", "Peinture", 5, true)));
        when(repository.categoryExists(eq("Plomberie"), eq("plomberie"), eq(CATEGORY))).thenReturn(true);

        assertError(() -> service.updateCategory(ADMIN, CATEGORY, "Plomberie", null), HttpStatus.CONFLICT);
        verify(repository, never()).renameCategory(any(), anyString());
        verify(repository, never()).categoryExists(anyString(), anyString(), isNull());
    }

    private static void assertError(Runnable call, HttpStatus expected) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(ApiException.class,
                ex -> assertThat(ex.getStatus()).isEqualTo(expected));
    }
}
