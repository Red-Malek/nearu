package com.nearu.backend.servicerequest.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

import com.nearu.backend.servicerequest.RequestTiming;
import com.nearu.backend.servicerequest.ServiceRequestStatus;

/**
 * Demande reçue par un prestataire : données prêtes pour la section « Demandes »
 * de son tableau de bord (GET /api/service-requests/received).
 */
public record ReceivedRequestResponse(
        UUID id,
        String customerName,
        String title,
        String description,
        String serviceName,
        RequestTiming timing,
        String timingLabel,
        boolean urgent,
        LocalDate preferredDate,
        LocalTime preferredTime,
        String governorateName,
        String addressLine,
        String addressNote,
        Double latitude,
        Double longitude,
        ServiceRequestStatus status,
        String statusLabel,
        Instant createdAt,
        /** US11: proposed or confirmed appointment, null if none. */
        Instant appointmentStart,
        Instant appointmentEnd,
        /** Start date written in the accepted quote, used to prefill the proposal form. */
        Instant acceptedQuoteStart,
        /** True when the customer declined the last proposed slot and no new one was proposed yet. */
        boolean appointmentDeclined,
        /** The provider can propose (or change) a slot: quote accepted, appointment not confirmed yet. */
        boolean canProposeAppointment,
        /** US12: the appointment is confirmed, the provider can mark the job done. */
        boolean canComplete,
        /** US13: review left by the customer on the completed job, null if none. */
        Integer reviewRating,
        String reviewComment,
        /** US15: true if the customer cancelled, false if the provider did, null if the request is not cancelled. */
        Boolean cancelledByCustomer,
        String cancelReason,
        /** US15: the provider can still cancel (the job is not done). */
        boolean canCancel) {
}
