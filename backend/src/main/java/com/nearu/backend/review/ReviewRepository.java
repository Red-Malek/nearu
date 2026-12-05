package com.nearu.backend.review;

import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.nearu.backend.servicerequest.ServiceRequestStatus;

/**
 * SQL for US13 (customer review), on the existing V1 tables.
 * A review is linked to the appointment of the request (reviews.appointment_id is UNIQUE: one review per job).
 */
@Repository
public class ReviewRepository {

    private final JdbcClient jdbc;

    public ReviewRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Who owns the request and where it stands. */
    public record RequestRow(UUID customerId, UUID professionalId, ServiceRequestStatus status) {
    }

    /** Locks the request until the end of the transaction (two clicks at the same time cannot both win). */
    public Optional<RequestRow> lockRequest(UUID requestId) {
        return jdbc.sql("""
                SELECT customer_id, professional_id, status FROM service_requests
                WHERE id = :requestId
                FOR UPDATE
                """)
            .param("requestId", requestId)
            .query((rs, rowNum) -> new RequestRow(rs.getObject("customer_id", UUID.class),
                    rs.getObject("professional_id", UUID.class),
                    ServiceRequestStatus.valueOf(rs.getString("status"))))
            .optional();
    }

    public Optional<UUID> findAppointmentId(UUID requestId) {
        return jdbc.sql("SELECT id FROM appointments WHERE service_request_id = :requestId")
            .param("requestId", requestId)
            .query(UUID.class)
            .optional();
    }

    public boolean reviewExists(UUID appointmentId) {
        return jdbc.sql("SELECT COUNT(*) FROM reviews WHERE appointment_id = :appointmentId")
            .param("appointmentId", appointmentId)
            .query(Integer.class)
            .single() > 0;
    }

    public void insert(UUID appointmentId, RequestRow request, int rating, String comment) {
        jdbc.sql("""
                INSERT INTO reviews (appointment_id, customer_id, professional_id, rating, comment)
                VALUES (:appointmentId, :customerId, :professionalId, :rating, :comment)
                """)
            .param("appointmentId", appointmentId)
            .param("customerId", request.customerId())
            .param("professionalId", request.professionalId())
            .param("rating", rating)
            .param("comment", comment)
            .update();
    }

    /**
     * Recomputes the provider's average and count from the published reviews (US14 reads these columns).
     * Recomputing from the table, instead of adding to the old average, keeps the values always correct.
     */
    public void refreshProviderRating(UUID professionalId) {
        jdbc.sql("""
                UPDATE professional_profiles p SET
                    avg_rating = COALESCE((SELECT ROUND(AVG(r.rating), 2) FROM reviews r
                                           WHERE r.professional_id = p.user_id AND r.status = 'PUBLISHED'), 0),
                    review_count = (SELECT COUNT(*) FROM reviews r
                                    WHERE r.professional_id = p.user_id AND r.status = 'PUBLISHED'),
                    updated_at = now()
                WHERE p.user_id = :professionalId
                """)
            .param("professionalId", professionalId)
            .update();
    }
}
