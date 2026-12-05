package com.nearu.backend.review;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * US13 endpoint: POST /api/service-requests/mine/{id}/review.
 * The CUSTOMER role is checked in SecurityConfig (/mine/**), ownership and rules in ReviewService.
 * Returns 201; the page reloads the request to show the review.
 */
@RestController
@RequestMapping("/api/service-requests/mine")
public class ReviewController {

    /** Body: rating from 1 to 5 and a comment. Checked in ReviewService (clear French messages). */
    public record CreateReviewRequest(Integer rating, String comment) {
    }

    private final ReviewService service;

    public ReviewController(ReviewService service) {
        this.service = service;
    }

    @PostMapping("/{requestId}/review")
    public ResponseEntity<Void> create(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID requestId,
            @RequestBody CreateReviewRequest body) {
        service.create(UUID.fromString(jwt.getSubject()), requestId, body.rating(), body.comment());
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }
}
