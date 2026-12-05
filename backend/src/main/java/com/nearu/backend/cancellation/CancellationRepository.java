package com.nearu.backend.cancellation;

import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.nearu.backend.servicerequest.ServiceRequestStatus;

/** SQL for US15 (cancellation), on the existing V1 columns (cancelled_by, cancel_reason, cancelled_at). */
@Repository
public class CancellationRepository {

    private final JdbcClient jdbc;

    public CancellationRepository(JdbcClient jdbc) {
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

    public void cancelRequest(UUID requestId, UUID actorId, String reason) {
        jdbc.sql("""
                UPDATE service_requests
                SET status = 'CANCELLED', cancelled_by = :actorId, cancel_reason = :reason, updated_at = now()
                WHERE id = :requestId
                """)
            .param("requestId", requestId)
            .param("actorId", actorId)
            .param("reason", reason)
            .update();
    }

    /** A quote still waiting for the customer's answer is cancelled too (an accepted quote stays as history). */
    public void cancelPendingQuotes(UUID requestId) {
        jdbc.sql("""
                UPDATE quotes SET status = 'CANCELLED', updated_at = now(), version = version + 1
                WHERE request_id = :requestId AND status = 'PENDING'
                """)
            .param("requestId", requestId)
            .update();
    }

    /** The appointment, proposed or confirmed, is cancelled with who, why and when. */
    public void cancelAppointment(UUID requestId, UUID actorId, String reason) {
        jdbc.sql("""
                UPDATE appointments
                SET status = 'CANCELLED', cancelled_by = :actorId, cancel_reason = :reason,
                    cancelled_at = now(), updated_at = now()
                WHERE service_request_id = :requestId AND status = 'SCHEDULED'
                """)
            .param("requestId", requestId)
            .param("actorId", actorId)
            .param("reason", reason)
            .update();
    }

    public void recordHistory(UUID requestId, ServiceRequestStatus from, UUID actorId, String reason) {
        jdbc.sql("""
                INSERT INTO status_history (entity_type, entity_id, from_status, to_status, actor_id, reason)
                VALUES ('SERVICE_REQUEST', :requestId, :from, 'CANCELLED', :actorId, :reason)
                """)
            .param("requestId", requestId)
            .param("from", from.name())
            .param("actorId", actorId)
            .param("reason", reason)
            .update();
    }
}
