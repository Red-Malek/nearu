package com.nearu.backend.appointment;

import java.time.Instant;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/**
 * US11 / US12 endpoints. Roles are checked in SecurityConfig, ownership and transitions in AppointmentService.
 * <ul>
 * <li>provider: PUT /{id}/appointment (propose or change), PATCH /{id}/complete;</li>
 * <li>customer: POST /mine/{id}/appointment/confirm and /decline.</li>
 * </ul>
 * Each call returns 204; the pages reload the request to show the new status.
 */
@RestController
@RequestMapping("/api/service-requests")
public class AppointmentController {

    /** Body of the proposal: start of the appointment (ISO-8601, e.g. 2026-12-07T13:00:00Z). */
    public record ProposeAppointmentRequest(@NotNull(message = "La date du rendez-vous est obligatoire.") Instant start) {
    }

    private final AppointmentService service;

    public AppointmentController(AppointmentService service) {
        this.service = service;
    }

    @PutMapping("/{requestId}/appointment")
    public ResponseEntity<Void> propose(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID requestId,
            @Valid @RequestBody ProposeAppointmentRequest body) {
        service.propose(userId(jwt), requestId, body.start());
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{requestId}/complete")
    public ResponseEntity<Void> complete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID requestId) {
        service.complete(userId(jwt), requestId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/mine/{requestId}/appointment/confirm")
    public ResponseEntity<Void> confirm(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID requestId) {
        service.confirm(userId(jwt), requestId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/mine/{requestId}/appointment/decline")
    public ResponseEntity<Void> decline(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID requestId) {
        service.decline(userId(jwt), requestId);
        return ResponseEntity.noContent().build();
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
