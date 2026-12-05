package com.nearu.backend.review;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nearu.backend.common.error.ApiException;
import com.nearu.backend.review.ReviewRepository.RequestRow;
import com.nearu.backend.servicerequest.ServiceRequestStatus;

/**
 * US13: the customer of a completed job leaves one review (rating 1 to 5 + comment).
 * Someone who is not the customer of the request gets "not found", like in the rest of the API.
 */
@Service
public class ReviewService {

    static final String NOT_FOUND = "Cette demande est introuvable.";

    static final String NOT_COMPLETED = "Vous pourrez laisser un avis une fois le travail terminé.";

    static final String ALREADY_REVIEWED = "Vous avez déjà laissé un avis pour cette demande.";

    static final int MAX_COMMENT_LENGTH = 1000;

    private final ReviewRepository repository;

    public ReviewService(ReviewRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void create(UUID customerId, UUID requestId, Integer rating, String comment) {
        // Input first: simple 400 errors, no database access needed
        if (rating == null || rating < 1 || rating > 5) {
            throw ApiException.badRequest("La note doit être comprise entre 1 et 5.");
        }
        String text = comment == null ? "" : comment.trim();
        if (text.isEmpty()) {
            throw ApiException.badRequest("Le commentaire est obligatoire.");
        }
        if (text.length() > MAX_COMMENT_LENGTH) {
            throw ApiException.badRequest("Le commentaire ne doit pas dépasser " + MAX_COMMENT_LENGTH + " caractères.");
        }

        RequestRow request = repository.lockRequest(requestId)
            .filter(r -> r.customerId().equals(customerId))
            .orElseThrow(() -> ApiException.notFound(NOT_FOUND));
        if (request.status() != ServiceRequestStatus.COMPLETED) {
            throw ApiException.conflict(NOT_COMPLETED);
        }
        // A completed request always has its appointment (US12 completes the appointment)
        UUID appointmentId = repository.findAppointmentId(requestId)
            .orElseThrow(() -> ApiException.conflict(NOT_COMPLETED));
        if (repository.reviewExists(appointmentId)) {
            throw ApiException.conflict(ALREADY_REVIEWED);
        }

        repository.insert(appointmentId, request, rating, text);
        repository.refreshProviderRating(request.professionalId());
    }
}
