package com.nearu.backend.messaging;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.nearu.backend.messaging.MessagingService.ConversationSummary;
import com.nearu.backend.messaging.MessagingService.ConversationThread;

/**
 * US19 endpoints. SecurityConfig lets customers and providers in (/api/conversations/**);
 * MessagingService checks that the user is the customer or the provider of the request.
 */
@RestController
@RequestMapping("/api/conversations")
public class MessagingController {

    public record SendMessageRequest(String body) {
    }

    private final MessagingService service;

    public MessagingController(MessagingService service) {
        this.service = service;
    }

    @GetMapping
    public List<ConversationSummary> list(@AuthenticationPrincipal Jwt jwt) {
        return service.conversations(UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/{requestId}")
    public ConversationThread thread(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID requestId) {
        return service.thread(UUID.fromString(jwt.getSubject()), requestId);
    }

    @PostMapping("/{requestId}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public ConversationThread send(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID requestId,
            @RequestBody SendMessageRequest body) {
        return service.send(UUID.fromString(jwt.getSubject()), requestId, body.body());
    }
}
