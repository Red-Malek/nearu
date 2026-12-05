package com.nearu.backend.cancellation;

import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nearu.backend.cancellation.CancellationRepository.RequestRow;
import com.nearu.backend.common.error.ApiException;
import com.nearu.backend.servicerequest.ServiceRequestStatus;

/**
 * US15: the customer or the provider of a request cancels it, as long as the job is not done.
 * <ul>
 * <li>allowed: En attente, Devis envoyé, Devis accepté, Rendez-vous confirmé;</li>
 * <li>refused (409): Terminée, Refusée, Devis refusé, Annulée, Expirée;</li>
 * <li>the pending quote and the appointment (proposed or confirmed) are cancelled at the same time.</li>
 * </ul>
 * Someone who is not the customer / provider of the request gets "not found", like in the rest of the API.
 */
@Service
public class CancellationService {

    static final Set<ServiceRequestStatus> CANCELLABLE = EnumSet.of(ServiceRequestStatus.SUBMITTED,
            ServiceRequestStatus.QUOTED, ServiceRequestStatus.QUOTE_ACCEPTED, ServiceRequestStatus.SCHEDULED);

    static final String NOT_FOUND = "Cette demande est introuvable.";

    static final int MAX_REASON_LENGTH = 500;

    private final CancellationRepository repository;

    public CancellationService(CancellationRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void cancelByCustomer(UUID customerId, UUID requestId, String reason) {
        cancel(customerId, requestId, reason, true);
    }

    @Transactional
    public void cancelByProvider(UUID professionalId, UUID requestId, String reason) {
        cancel(professionalId, requestId, reason, false);
    }

    /** True if a request in this status can still be cancelled (used by the pages to show the button). */
    public static boolean canCancel(ServiceRequestStatus status) {
        return CANCELLABLE.contains(status);
    }

    private void cancel(UUID actorId, UUID requestId, String reason, boolean asCustomer) {
        String text = reason == null || reason.isBlank() ? null : reason.trim();
        if (text != null && text.length() > MAX_REASON_LENGTH) {
            throw ApiException.badRequest("Le motif ne doit pas dépasser " + MAX_REASON_LENGTH + " caractères.");
        }

        RequestRow request = repository.lockRequest(requestId)
            .filter(r -> actorId.equals(asCustomer ? r.customerId() : r.professionalId()))
            .orElseThrow(() -> ApiException.notFound(NOT_FOUND));
        if (!canCancel(request.status())) {
            throw ApiException.conflict(refusalMessage(request.status()));
        }

        repository.cancelRequest(requestId, actorId, text);
        repository.cancelPendingQuotes(requestId);
        repository.cancelAppointment(requestId, actorId, text);
        repository.recordHistory(requestId, request.status(), actorId, text);
    }

    private static String refusalMessage(ServiceRequestStatus status) {
        return switch (status) {
            case COMPLETED -> "Le travail est terminé : la demande ne peut plus être annulée.";
            case CANCELLED -> "Cette demande est déjà annulée.";
            default -> "Cette demande ne peut plus être annulée (statut actuel : " + status.getLabel() + ").";
        };
    }
}
