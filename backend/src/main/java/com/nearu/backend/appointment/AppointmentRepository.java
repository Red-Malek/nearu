package com.nearu.backend.appointment;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.nearu.backend.servicerequest.ServiceRequestStatus;

/**
 * SQL for US11 (appointment) and US12 (job completed), on the existing V1 tables.
 * <p>
 * No schema change: the appointments table has no "proposed" status, so the request status tells
 * the step. An appointment row while the request is still QUOTE_ACCEPTED is a proposal waiting for the
 * customer; when the customer confirms, the request becomes SCHEDULED.
 */
@Repository
public class AppointmentRepository {

    /** History entity used for appointment events (entity_id = the request id). */
    static final String HISTORY_APPOINTMENT = "APPOINTMENT";

    static final String HISTORY_REQUEST = "SERVICE_REQUEST";

    private final JdbcClient jdbc;

    public AppointmentRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Who owns the request and where it stands. */
    public record RequestRow(UUID customerId, UUID professionalId, ServiceRequestStatus status) {
    }

    /** The quote the customer accepted: the appointment is linked to it, its duration gives the end time. */
    public record AcceptedQuote(UUID id, int durationMinutes) {
    }

    /** Proposed or confirmed time slot. */
    public record AppointmentRow(Instant start, Instant end) {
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

    public Optional<AcceptedQuote> findAcceptedQuote(UUID requestId) {
        return jdbc.sql("""
                SELECT id, estimated_duration_minutes FROM quotes
                WHERE request_id = :requestId AND status = 'ACCEPTED'
                """)
            .param("requestId", requestId)
            .query((rs, rowNum) -> new AcceptedQuote(rs.getObject("id", UUID.class),
                    rs.getInt("estimated_duration_minutes")))
            .optional();
    }

    public Optional<AppointmentRow> findAppointment(UUID requestId) {
        return jdbc.sql("""
                SELECT scheduled_start, scheduled_end FROM appointments
                WHERE service_request_id = :requestId
                """)
            .param("requestId", requestId)
            .query((rs, rowNum) -> new AppointmentRow(instant(rs, "scheduled_start"), instant(rs, "scheduled_end")))
            .optional();
    }

    /** Creates the proposal, or replaces the time of the current proposal (one appointment per request). */
    public void saveProposal(UUID requestId, UUID quoteId, RequestRow request, Instant start, Instant end) {
        jdbc.sql("""
                INSERT INTO appointments (service_request_id, quote_id, customer_id, professional_id,
                                          scheduled_start, scheduled_end)
                VALUES (:requestId, :quoteId, :customerId, :professionalId, :start, :end)
                ON CONFLICT (service_request_id)
                DO UPDATE SET scheduled_start = EXCLUDED.scheduled_start,
                              scheduled_end = EXCLUDED.scheduled_end,
                              updated_at = now()
                """)
            .param("requestId", requestId)
            .param("quoteId", quoteId)
            .param("customerId", request.customerId())
            .param("professionalId", request.professionalId())
            .param("start", Timestamp.from(start))
            .param("end", Timestamp.from(end))
            .update();
    }

    /** The customer declined the proposed time: the slot is removed so the provider can propose another one. */
    public void deleteProposal(UUID requestId) {
        jdbc.sql("DELETE FROM appointments WHERE service_request_id = :requestId")
            .param("requestId", requestId)
            .update();
    }

    public void markAppointmentCompleted(UUID requestId) {
        jdbc.sql("""
                UPDATE appointments
                SET status = 'COMPLETED', completed_at = now(), updated_at = now()
                WHERE service_request_id = :requestId
                """)
            .param("requestId", requestId)
            .update();
    }

    /** Changes the request status only if it is still {@code from}; returns the number of rows changed. */
    public int changeRequestStatus(UUID requestId, ServiceRequestStatus from, ServiceRequestStatus to) {
        return jdbc.sql("""
                UPDATE service_requests
                SET status = :to, updated_at = now()
                WHERE id = :requestId AND status = :from
                """)
            .param("to", to.name())
            .param("from", from.name())
            .param("requestId", requestId)
            .update();
    }

    public void recordHistory(String entityType, UUID entityId, String from, String to, UUID actorId) {
        jdbc.sql("""
                INSERT INTO status_history (entity_type, entity_id, from_status, to_status, actor_id)
                VALUES (:entityType, :entityId, :from, :to, :actorId)
                """)
            .param("entityType", entityType)
            .param("entityId", entityId)
            .param("from", from)
            .param("to", to)
            .param("actorId", actorId)
            .update();
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
