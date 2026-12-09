package com.nearu.backend.messaging;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * SQL for US19 (messages about a request), on the V1 tables conversations and messages.
 * One conversation per request (conversations.service_request_id is UNIQUE), created with the first message.
 */
@Repository
public class MessagingRepository {

    /** The two people of a request: only they can read or write its conversation. */
    public record Participants(UUID customerId, UUID professionalId, String title, String customerName,
            String professionalName) {
    }

    public record MessageRow(UUID id, UUID senderId, String body, Instant sentAt) {
    }

    public record ConversationRow(UUID requestId, String title, UUID customerId, String customerName,
            String professionalName, String lastMessage, Instant lastMessageAt, int unread) {
    }

    private final JdbcClient jdbc;

    public MessagingRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Participants> findParticipants(UUID requestId) {
        return jdbc.sql("""
                SELECT sr.customer_id, sr.professional_id, sr.title, u.full_name, p.display_name
                FROM service_requests sr
                JOIN users u ON u.id = sr.customer_id
                JOIN professional_profiles p ON p.user_id = sr.professional_id
                WHERE sr.id = :requestId
                """)
            .param("requestId", requestId)
            .query((rs, i) -> new Participants(rs.getObject("customer_id", UUID.class),
                    rs.getObject("professional_id", UUID.class), rs.getString("title"), rs.getString("full_name"),
                    rs.getString("display_name")))
            .optional();
    }

    /** Returns the conversation of the request, creating it if needed (safe if two messages arrive together). */
    public UUID conversationFor(UUID requestId, Participants participants) {
        jdbc.sql("""
                INSERT INTO conversations (service_request_id, customer_id, professional_id)
                VALUES (:requestId, :customerId, :professionalId)
                ON CONFLICT (service_request_id) DO NOTHING
                """)
            .param("requestId", requestId)
            .param("customerId", participants.customerId())
            .param("professionalId", participants.professionalId())
            .update();
        return jdbc.sql("SELECT id FROM conversations WHERE service_request_id = :requestId")
            .param("requestId", requestId)
            .query(UUID.class)
            .single();
    }

    public void insertMessage(UUID conversationId, UUID senderId, String body) {
        jdbc.sql("""
                INSERT INTO messages (conversation_id, sender_id, body) VALUES (:conversationId, :senderId, :body)
                """)
            .param("conversationId", conversationId)
            .param("senderId", senderId)
            .param("body", body)
            .update();
        jdbc.sql("UPDATE conversations SET last_message_at = now(), updated_at = now() WHERE id = :id")
            .param("id", conversationId)
            .update();
    }

    /** The whole history of the request, oldest first (empty if nobody wrote yet). */
    public List<MessageRow> findMessages(UUID requestId) {
        return jdbc.sql("""
                SELECT m.id, m.sender_id, m.body, m.sent_at
                FROM messages m
                JOIN conversations c ON c.id = m.conversation_id
                WHERE c.service_request_id = :requestId
                ORDER BY m.sent_at, m.id
                """)
            .param("requestId", requestId)
            .query((rs, i) -> new MessageRow(rs.getObject("id", UUID.class), rs.getObject("sender_id", UUID.class),
                    rs.getString("body"), rs.getTimestamp("sent_at").toInstant()))
            .list();
    }

    /** The reader has now seen the other person's messages. */
    public void markRead(UUID requestId, UUID readerId) {
        jdbc.sql("""
                UPDATE messages m SET read_at = now(), updated_at = now()
                FROM conversations c
                WHERE c.id = m.conversation_id AND c.service_request_id = :requestId
                  AND m.sender_id <> :readerId AND m.read_at IS NULL
                """)
            .param("requestId", requestId)
            .param("readerId", readerId)
            .update();
    }

    /** The conversations of a user (as customer or as provider), most recent first. */
    public List<ConversationRow> findConversations(UUID userId) {
        return jdbc.sql("""
                SELECT c.service_request_id, sr.title, c.customer_id, u.full_name, p.display_name, c.last_message_at,
                       (SELECT m.body FROM messages m WHERE m.conversation_id = c.id
                        ORDER BY m.sent_at DESC, m.id DESC LIMIT 1) AS last_body,
                       (SELECT COUNT(*) FROM messages m WHERE m.conversation_id = c.id
                        AND m.sender_id <> :userId AND m.read_at IS NULL) AS unread
                FROM conversations c
                JOIN service_requests sr ON sr.id = c.service_request_id
                JOIN users u ON u.id = c.customer_id
                JOIN professional_profiles p ON p.user_id = c.professional_id
                WHERE c.customer_id = :userId OR c.professional_id = :userId
                ORDER BY c.last_message_at DESC NULLS LAST
                """)
            .param("userId", userId)
            .query((rs, i) -> new ConversationRow(rs.getObject("service_request_id", UUID.class),
                    rs.getString("title"), rs.getObject("customer_id", UUID.class), rs.getString("full_name"),
                    rs.getString("display_name"), rs.getString("last_body"),
                    rs.getTimestamp("last_message_at") == null ? null : rs.getTimestamp("last_message_at").toInstant(),
                    rs.getInt("unread")))
            .list();
    }
}
