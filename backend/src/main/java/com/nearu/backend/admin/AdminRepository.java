package com.nearu.backend.admin;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * SQL for US17 (administration), on the existing V1 tables: service_categories and reviews.
 * No new table: a category is hidden with "active = false", a review with "status = 'HIDDEN'".
 */
@Repository
public class AdminRepository {

    /** A category as the administrator sees it (active or not). */
    public record CategoryRow(UUID id, String slug, String name, int sortOrder, boolean active) {
    }

    /** A review with the names needed to moderate it. */
    public record ReviewRow(UUID id, UUID professionalId, String professionalName, String customerName, int rating,
            String comment, String status, Instant createdAt) {
    }

    private final JdbcClient jdbc;

    public AdminRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<CategoryRow> findAllCategories() {
        return jdbc.sql("SELECT id, slug, name, sort_order, active FROM service_categories ORDER BY sort_order, name")
            .query((rs, i) -> new CategoryRow(rs.getObject("id", UUID.class), rs.getString("slug"),
                    rs.getString("name"), rs.getInt("sort_order"), rs.getBoolean("active")))
            .list();
    }

    public Optional<CategoryRow> findCategory(UUID id) {
        return jdbc.sql("SELECT id, slug, name, sort_order, active FROM service_categories WHERE id = :id")
            .param("id", id)
            .query((rs, i) -> new CategoryRow(rs.getObject("id", UUID.class), rs.getString("slug"),
                    rs.getString("name"), rs.getInt("sort_order"), rs.getBoolean("active")))
            .optional();
    }

    /** True if another category already uses this name (case and accents compared as typed) or this slug. */
    public boolean categoryExists(String name, String slug, UUID exceptId) {
        return jdbc.sql("""
                SELECT COUNT(*) FROM service_categories
                WHERE (lower(name) = lower(:name) OR slug = :slug)
                  AND (CAST(:exceptId AS uuid) IS NULL OR id <> CAST(:exceptId AS uuid))
                """)
            .param("name", name)
            .param("slug", slug)
            .param("exceptId", exceptId)
            .query(Integer.class)
            .single() > 0;
    }

    /** New categories go to the end of the list. */
    public UUID insertCategory(String slug, String name) {
        return jdbc.sql("""
                INSERT INTO service_categories (slug, name, sort_order)
                VALUES (:slug, :name, (SELECT COALESCE(MAX(sort_order), 0) + 1 FROM service_categories))
                RETURNING id
                """)
            .param("slug", slug)
            .param("name", name)
            .query(UUID.class)
            .single();
    }

    /** The slug is kept on rename: links already shared keep working. */
    public void renameCategory(UUID id, String name) {
        jdbc.sql("UPDATE service_categories SET name = :name, updated_at = now() WHERE id = :id")
            .param("id", id)
            .param("name", name)
            .update();
    }

    public void setCategoryActive(UUID id, boolean active) {
        jdbc.sql("UPDATE service_categories SET active = :active, updated_at = now() WHERE id = :id")
            .param("id", id)
            .param("active", active)
            .update();
    }

    /** Latest reviews first, published and hidden. */
    public List<ReviewRow> findLatestReviews(int limit) {
        return jdbc.sql("""
                SELECT r.id, r.professional_id, p.display_name, u.full_name, r.rating, r.comment, r.status, r.created_at
                FROM reviews r
                JOIN professional_profiles p ON p.user_id = r.professional_id
                JOIN users u ON u.id = r.customer_id
                ORDER BY r.created_at DESC
                LIMIT :limit
                """)
            .param("limit", limit)
            .query((rs, i) -> new ReviewRow(rs.getObject("id", UUID.class),
                    rs.getObject("professional_id", UUID.class), rs.getString("display_name"),
                    rs.getString("full_name"), rs.getInt("rating"), rs.getString("comment"), rs.getString("status"),
                    rs.getTimestamp("created_at").toInstant()))
            .list();
    }

    /** Returns the provider of the review, or empty if the review does not exist. */
    public Optional<UUID> findReviewProfessional(UUID reviewId) {
        return jdbc.sql("SELECT professional_id FROM reviews WHERE id = :id FOR UPDATE")
            .param("id", reviewId)
            .query(UUID.class)
            .optional();
    }

    public void setReviewStatus(UUID reviewId, String status) {
        jdbc.sql("UPDATE reviews SET status = :status, updated_at = now() WHERE id = :id")
            .param("id", reviewId)
            .param("status", status)
            .update();
    }

    /** Keeps a trace of each moderation action (V1 table audit_log). */
    public void audit(UUID adminId, String action, String entityType, UUID entityId) {
        jdbc.sql("""
                INSERT INTO audit_log (actor_id, action, entity_type, entity_id)
                VALUES (:actor, :action, :type, :entity)
                """)
            .param("actor", adminId)
            .param("action", action)
            .param("type", entityType)
            .param("entity", entityId)
            .update();
    }
}
