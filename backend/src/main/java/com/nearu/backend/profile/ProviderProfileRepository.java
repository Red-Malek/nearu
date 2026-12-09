package com.nearu.backend.profile;

import com.nearu.backend.photo.PhotoService;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Plain SQL, same approach as the search: read-only, only ACTIVE users are visible. */
@Repository
public class ProviderProfileRepository {

    private static final String PROFILE_SQL = """
            SELECT p.user_id,
                   p.display_name,
                   p.bio,
                   g.name AS city,
                   p.service_radius_km,
                   ROUND(p.avg_rating, 1) AS avg_rating,
                   p.review_count,
                   ARRAY(
                       SELECT c.name
                       FROM professional_services ps
                       JOIN service_categories c ON c.id = ps.category_id
                       WHERE ps.professional_id = p.user_id AND c.active
                       ORDER BY c.sort_order
                   ) AS services,
                   (SELECT f.id FROM stored_files f
                    WHERE f.owner_id = p.user_id AND f.purpose = 'PROFILE_PHOTO' AND f.deleted_at IS NULL
                    ORDER BY f.created_at DESC LIMIT 1) AS photo_id
            FROM professional_profiles p
            JOIN users u ON u.id = p.user_id AND u.status = 'ACTIVE'
            LEFT JOIN governorates g ON g.id = p.governorate_id
            WHERE p.user_id = :id
            """;

    private final JdbcClient jdbc;

    public ProviderProfileRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<ProviderProfile> findActiveById(UUID id) {
        return jdbc.sql(PROFILE_SQL)
                .param("id", id)
                .query((rs, i) -> new ProviderProfile(
                        rs.getObject("user_id", UUID.class),
                        rs.getString("display_name"),
                        rs.getString("bio"),
                        rs.getString("city"),
                        rs.getInt("service_radius_km"),
                        toList(rs.getArray("services")),
                        rs.getDouble("avg_rating"),
                        rs.getInt("review_count"),
                        List.of(),
                        rs.getObject("photo_id", UUID.class) == null ? null
                                : PhotoService.urlOf(rs.getObject("photo_id", UUID.class))))
                .optional();
    }

    /** US14: published reviews of the provider, newest first (hidden reviews are never shown). */
    public List<PublicReview> findPublishedReviews(UUID professionalId) {
        return jdbc.sql("""
                SELECT r.rating, r.comment, r.created_at, u.full_name
                FROM reviews r
                JOIN users u ON u.id = r.customer_id
                WHERE r.professional_id = :id AND r.status = 'PUBLISHED'
                ORDER BY r.created_at DESC
                LIMIT 50
                """)
                .param("id", professionalId)
                .query((rs, i) -> new PublicReview(
                        rs.getInt("rating"),
                        rs.getString("comment"),
                        PublicReview.shortName(rs.getString("full_name")),
                        rs.getTimestamp("created_at").toInstant()))
                .list();
    }

    private static List<String> toList(java.sql.Array array) throws SQLException {
        return List.of((String[]) array.getArray());
    }
}
