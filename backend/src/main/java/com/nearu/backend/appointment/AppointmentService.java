package com.nearu.backend.appointment;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nearu.backend.appointment.AppointmentRepository.AcceptedQuote;
import com.nearu.backend.appointment.AppointmentRepository.AppointmentRow;
import com.nearu.backend.appointment.AppointmentRepository.RequestRow;
import com.nearu.backend.common.error.ApiException;
import com.nearu.backend.servicerequest.ServiceRequestStatus;

/**
 * US11 (appointment) and US12 (job completed). Rules:
 * <ul>
 * <li>after "Devis accepté", the provider of the request proposes a future date (he can change it until the
 * customer answers);</li>
 * <li>the customer of the request confirms it (request becomes "Rendez-vous confirmé") or declines it
 * (the slot is removed, the provider proposes another one);</li>
 * <li>after confirmation, the provider marks the job "Terminée"; nothing else is possible after that.</li>
 * </ul>
 * Someone who is not the customer / provider of the request gets "not found", like in the rest of the API.
 */
@Service
public class AppointmentService {

    static final String NOT_FOUND = "Cette demande est introuvable.";

    static final String COMPLETED = "Cette demande est terminée : aucune action n'est plus possible.";

    static final String ALREADY_CONFIRMED = "Le rendez-vous est déjà confirmé.";

    static final String NO_PROPOSAL = "Aucun créneau n'a encore été proposé par le prestataire.";

    private final AppointmentRepository repository;

    private final Clock clock;

    @Autowired
    public AppointmentService(AppointmentRepository repository) {
        this(repository, Clock.systemUTC());
    }

    AppointmentService(AppointmentRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** Provider proposes (or changes) the appointment time. */
    @Transactional
    public void propose(UUID professionalId, UUID requestId, Instant start) {
        RequestRow request = repository.lockRequest(requestId)
            .filter(r -> r.professionalId().equals(professionalId))
            .orElseThrow(() -> ApiException.notFound(NOT_FOUND));
        rejectIfClosed(request.status());
        if (request.status() != ServiceRequestStatus.QUOTE_ACCEPTED) {
            throw ApiException.conflict("Un rendez-vous ne peut être proposé qu'après l'acceptation du devis "
                    + "(statut actuel : " + request.status().getLabel() + ").");
        }
        if (start == null || !start.isAfter(Instant.now(clock))) {
            throw ApiException.badRequest("La date du rendez-vous doit être dans le futur.");
        }
        AcceptedQuote quote = repository.findAcceptedQuote(requestId)
            .orElseThrow(() -> ApiException.conflict("Aucun devis accepté pour cette demande."));

        Instant end = start.plus(Duration.ofMinutes(quote.durationMinutes()));
        repository.saveProposal(requestId, quote.id(), request, start, end);
        repository.recordHistory(AppointmentRepository.HISTORY_APPOINTMENT, requestId, null, "PROPOSED",
                professionalId);
    }

    /** Customer accepts the proposed time: the request becomes SCHEDULED ("Rendez-vous confirmé"). */
    @Transactional
    public void confirm(UUID customerId, UUID requestId) {
        RequestRow request = lockCustomerRequest(customerId, requestId);
        AppointmentRow appointment = requirePendingProposal(request, requestId);
        if (!appointment.start().isAfter(Instant.now(clock))) {
            throw ApiException.conflict("Ce créneau est déjà passé. Demandez au prestataire d'en proposer un autre.");
        }
        changeStatus(requestId, ServiceRequestStatus.QUOTE_ACCEPTED, ServiceRequestStatus.SCHEDULED, customerId);
    }

    /** Customer refuses the proposed time: the slot is removed, the provider can propose a new one. */
    @Transactional
    public void decline(UUID customerId, UUID requestId) {
        RequestRow request = lockCustomerRequest(customerId, requestId);
        requirePendingProposal(request, requestId);
        repository.deleteProposal(requestId);
        repository.recordHistory(AppointmentRepository.HISTORY_APPOINTMENT, requestId, "PROPOSED", "DECLINED",
                customerId);
    }

    /** Provider marks the job done (US12). Only after the appointment is confirmed. */
    @Transactional
    public void complete(UUID professionalId, UUID requestId) {
        RequestRow request = repository.lockRequest(requestId)
            .filter(r -> r.professionalId().equals(professionalId))
            .orElseThrow(() -> ApiException.notFound(NOT_FOUND));
        if (request.status() == ServiceRequestStatus.COMPLETED) {
            throw ApiException.conflict("Cette demande est déjà terminée.");
        }
        if (request.status() != ServiceRequestStatus.SCHEDULED) {
            throw ApiException.conflict("Le travail ne peut être marqué « Terminée » qu'après la confirmation "
                    + "du rendez-vous (statut actuel : " + request.status().getLabel() + ").");
        }
        changeStatus(requestId, ServiceRequestStatus.SCHEDULED, ServiceRequestStatus.COMPLETED, professionalId);
        repository.markAppointmentCompleted(requestId);
    }

    private RequestRow lockCustomerRequest(UUID customerId, UUID requestId) {
        return repository.lockRequest(requestId)
            .filter(r -> r.customerId().equals(customerId))
            .orElseThrow(() -> ApiException.notFound(NOT_FOUND));
    }

    /** The request must be QUOTE_ACCEPTED with a proposed slot waiting for the customer's answer. */
    private AppointmentRow requirePendingProposal(RequestRow request, UUID requestId) {
        rejectIfClosed(request.status());
        if (request.status() != ServiceRequestStatus.QUOTE_ACCEPTED) {
            throw ApiException.conflict("Cette demande n'attend pas de réponse sur un rendez-vous (statut : "
                    + request.status().getLabel() + ").");
        }
        return repository.findAppointment(requestId).orElseThrow(() -> ApiException.conflict(NO_PROPOSAL));
    }

    private static void rejectIfClosed(ServiceRequestStatus status) {
        if (status == ServiceRequestStatus.COMPLETED) {
            throw ApiException.conflict(COMPLETED);
        }
        if (status == ServiceRequestStatus.SCHEDULED) {
            throw ApiException.conflict(ALREADY_CONFIRMED);
        }
    }

    private void changeStatus(UUID requestId, ServiceRequestStatus from, ServiceRequestStatus to, UUID actorId) {
        if (repository.changeRequestStatus(requestId, from, to) != 1) {
            throw ApiException.conflict("Cette demande vient d'être modifiée. Rechargez la page.");
        }
        repository.recordHistory(AppointmentRepository.HISTORY_REQUEST, requestId, from.name(), to.name(), actorId);
    }
}
