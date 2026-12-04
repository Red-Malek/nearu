package com.nearu.backend.quote;

import java.net.URI;
import java.util.UUID;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nearu.backend.auth.EmailVerificationService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/service-requests")
public class QuoteController {

    private final QuoteService quoteService;

    private final EmailVerificationService emailVerification;

    public QuoteController(QuoteService quoteService, EmailVerificationService emailVerification) {
        this.quoteService = quoteService;
        this.emailVerification = emailVerification;
    }

    @PostMapping("/{requestId}/quotes")
    public ResponseEntity<Void> create(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID requestId,
            @Valid @RequestBody CreateQuoteRequest body) {

        // US01: an unverified email cannot send a quote
        emailVerification.requireVerifiedEmail(jwt);
        UUID professionalId = UUID.fromString(jwt.getSubject());

        Quote created = quoteService.create(
            professionalId,
            requestId,
            body
        );

        return ResponseEntity
            .created(URI.create("/api/quotes/" + created.getId()))
            .build();
    }
    @GetMapping("/quotes")
public ResponseEntity<List<QuoteResponse>> getMyQuotes(
        @AuthenticationPrincipal Jwt jwt) {

    UUID professionalId = UUID.fromString(jwt.getSubject());

    return ResponseEntity.ok(
        quoteService.getMyQuotes(professionalId)
    );
}

}