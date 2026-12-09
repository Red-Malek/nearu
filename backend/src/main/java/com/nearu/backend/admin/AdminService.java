package com.nearu.backend.admin;

import java.text.Normalizer;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nearu.backend.admin.AdminRepository.CategoryRow;
import com.nearu.backend.common.error.ApiException;
import com.nearu.backend.profile.PublicReview;
import com.nearu.backend.review.ReviewRepository;

/**
 * US17: the administrator manages the service categories and hides an inappropriate review.
 * The ADMIN role is checked in SecurityConfig (/api/admin/**); the rules are here.
 */
@Service
public class AdminService {

    static final int NAME_MIN = 2;

    static final int NAME_MAX = 60;

    static final int REVIEW_LIST_LIMIT = 100;

    static final String CATEGORY_NOT_FOUND = "Cette catégorie est introuvable.";

    static final String CATEGORY_EXISTS = "Une catégorie porte déjà ce nom.";

    static final String REVIEW_NOT_FOUND = "Cet avis est introuvable.";

    /** A category in the administration page. */
    public record AdminCategory(UUID id, String slug, String name, boolean active) {

        static AdminCategory from(CategoryRow row) {
            return new AdminCategory(row.id(), row.slug(), row.name(), row.active());
        }
    }

    /** A review in the moderation list; the status is also written in words. */
    public record AdminReview(UUID id, String professionalName, String author, int rating, String comment,
            boolean hidden, String statusLabel, Instant createdAt) {
    }

    private final AdminRepository repository;

    private final ReviewRepository reviewRepository;

    public AdminService(AdminRepository repository, ReviewRepository reviewRepository) {
        this.repository = repository;
        this.reviewRepository = reviewRepository;
    }

    @Transactional(readOnly = true)
    public List<AdminCategory> listCategories() {
        return repository.findAllCategories().stream().map(AdminCategory::from).toList();
    }

    @Transactional
    public AdminCategory createCategory(UUID adminId, String rawName) {
        String name = checkName(rawName);
        String slug = slugOf(name);
        if (repository.categoryExists(name, slug, null)) {
            throw ApiException.conflict(CATEGORY_EXISTS);
        }
        UUID id = repository.insertCategory(slug, name);
        repository.audit(adminId, "CATEGORY_CREATED", "service_category", id);
        return AdminCategory.from(repository.findCategory(id).orElseThrow());
    }

    /** Renames and/or activates/deactivates a category; a null field is left unchanged. */
    @Transactional
    public AdminCategory updateCategory(UUID adminId, UUID id, String rawName, Boolean active) {
        CategoryRow current = repository.findCategory(id)
            .orElseThrow(() -> ApiException.notFound(CATEGORY_NOT_FOUND));
        if (rawName != null) {
            String name = checkName(rawName);
            if (!name.equals(current.name())) {
                if (repository.categoryExists(name, slugOf(name), id)) {
                    throw ApiException.conflict(CATEGORY_EXISTS);
                }
                repository.renameCategory(id, name);
                repository.audit(adminId, "CATEGORY_RENAMED", "service_category", id);
            }
        }
        if (active != null && active != current.active()) {
            repository.setCategoryActive(id, active);
            repository.audit(adminId, active ? "CATEGORY_SHOWN" : "CATEGORY_HIDDEN", "service_category", id);
        }
        return AdminCategory.from(repository.findCategory(id).orElseThrow());
    }

    @Transactional(readOnly = true)
    public List<AdminReview> listReviews() {
        return repository.findLatestReviews(REVIEW_LIST_LIMIT).stream()
            .map(r -> {
                boolean hidden = "HIDDEN".equals(r.status());
                return new AdminReview(r.id(), r.professionalName(), PublicReview.shortName(r.customerName()),
                        r.rating(), r.comment(), hidden, hidden ? "Masqué" : "Publié", r.createdAt());
            })
            .toList();
    }

    /**
     * Hides (or shows again) a review. A hidden review is no longer public (US14 only reads PUBLISHED reviews)
     * and no longer counts in the provider's average, which is recomputed here.
     */
    @Transactional
    public void setReviewHidden(UUID adminId, UUID reviewId, boolean hidden) {
        UUID professionalId = repository.findReviewProfessional(reviewId)
            .orElseThrow(() -> ApiException.notFound(REVIEW_NOT_FOUND));
        repository.setReviewStatus(reviewId, hidden ? "HIDDEN" : "PUBLISHED");
        reviewRepository.refreshProviderRating(professionalId);
        repository.audit(adminId, hidden ? "REVIEW_HIDDEN" : "REVIEW_SHOWN", "review", reviewId);
    }

    private static String checkName(String rawName) {
        String name = rawName == null ? "" : rawName.trim().replaceAll("\\s+", " ");
        if (name.length() < NAME_MIN || name.length() > NAME_MAX) {
            throw ApiException.badRequest(
                    "Le nom de la catégorie doit contenir entre " + NAME_MIN + " et " + NAME_MAX + " caractères.");
        }
        if (slugOf(name).isEmpty()) {
            throw ApiException.badRequest("Le nom de la catégorie doit contenir des lettres ou des chiffres.");
        }
        return name;
    }

    /** "Électricité générale" → "electricite-generale" (same style as the seeded slugs). */
    static String slugOf(String name) {
        String noAccents = Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return noAccents.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-+|-+$)", "");
    }
}
