package com.nearu.backend.messaging;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nearu.backend.common.error.ApiException;
import com.nearu.backend.messaging.MessagingRepository.Participants;
import com.nearu.backend.profile.PublicReview;

/**
 * US19: the customer and the provider of a request exchange messages about it.
 * Rule 1: only these two people access the conversation (anyone else gets "not found", like the rest of the API).
 * Rule 2: the history is kept (messages are never deleted).
 */
@Service
public class MessagingService {

    static final String NOT_FOUND = "Cette conversation est introuvable.";

    static final int MAX_LENGTH = 2000;

    /** One message; "mine" tells the page which side to draw it on. */
    public record MessageView(UUID id, boolean mine, String senderName, String body, Instant sentAt) {
    }

    /** A request's conversation as seen by one participant. */
    public record ConversationThread(UUID requestId, String title, String otherName, List<MessageView> messages) {
    }

    /** One line of "Mes messages". */
    public record ConversationSummary(UUID requestId, String title, String otherName, String lastMessage,
            Instant lastMessageAt, int unread) {
    }

    private final MessagingRepository repository;

    public MessagingService(MessagingRepository repository) {
        this.repository = repository;
    }

    /** Reads the history and marks the other person's messages as read. */
    @Transactional
    public ConversationThread thread(UUID userId, UUID requestId) {
        Participants p = participantsFor(userId, requestId);
        repository.markRead(requestId, userId);
        return toThread(userId, requestId, p);
    }

    @Transactional
    public ConversationThread send(UUID userId, UUID requestId, String rawBody) {
        String body = rawBody == null ? "" : rawBody.trim();
        if (body.isEmpty()) {
            throw ApiException.badRequest("Le message est vide.");
        }
        if (body.length() > MAX_LENGTH) {
            throw ApiException.badRequest("Le message ne doit pas dépasser " + MAX_LENGTH + " caractères.");
        }
        Participants p = participantsFor(userId, requestId);
        UUID conversationId = repository.conversationFor(requestId, p);
        repository.insertMessage(conversationId, userId, body);
        return toThread(userId, requestId, p);
    }

    @Transactional(readOnly = true)
    public List<ConversationSummary> conversations(UUID userId) {
        return repository.findConversations(userId).stream()
            .map(c -> new ConversationSummary(c.requestId(), c.title(),
                    c.customerId().equals(userId) ? c.professionalName() : PublicReview.shortName(c.customerName()),
                    c.lastMessage(), c.lastMessageAt(), c.unread()))
            .toList();
    }

    private Participants participantsFor(UUID userId, UUID requestId) {
        return repository.findParticipants(requestId)
            .filter(p -> p.customerId().equals(userId) || p.professionalId().equals(userId))
            .orElseThrow(() -> ApiException.notFound(NOT_FOUND));
    }

    private ConversationThread toThread(UUID userId, UUID requestId, Participants p) {
        boolean isCustomer = p.customerId().equals(userId);
        String customer = PublicReview.shortName(p.customerName());
        String other = isCustomer ? p.professionalName() : customer;
        List<MessageView> messages = repository.findMessages(requestId).stream()
            .map(m -> {
                boolean fromCustomer = m.senderId().equals(p.customerId());
                return new MessageView(m.id(), m.senderId().equals(userId),
                        fromCustomer ? customer : p.professionalName(), m.body(), m.sentAt());
            })
            .toList();
        return new ConversationThread(requestId, p.title(), other, messages);
    }
}
