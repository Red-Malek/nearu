package com.nearu.backend.cancellation;

import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * US15 endpoints. Roles are checked in SecurityConfig, ownership and allowed statuses in CancellationService.
 * <ul>
 * <li>customer: POST /mine/{id}/cancel;</li>
 * <li>provider: PATCH /{id}/cancel.</li>
 * </ul>
 * Optional body {@code { "reason": "..." }}. Each call returns 204; the pages reload the request.
 */
@RestController
@RequestMapping("/api/service-requests")
public class CancellationController {

    /** Optional reason, at most 500 characters (checked in CancellationService). */
    public record CancelRequest(String reason) {
    }

    private final CancellationService service;

    public CancellationController(CancellationService service) {
        this.service = service;
    }

    @PostMapping("/mine/{requestId}/cancel")
    public ResponseEntity<Void> cancelByCustomer(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID requestId,
            @RequestBody(required = false) CancelRequest body) {
        service.cancelByCustomer(userId(jwt), requestId, body == null ? null : body.reason());
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{requestId}/cancel")
    public ResponseEntity<Void> cancelByProvider(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID requestId,
            @RequestBody(required = false) CancelRequest body) {
        service.cancelByProvider(userId(jwt), requestId, body == null ? null : body.reason());
        return ResponseEntity.noContent().build();
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
