package com.nearu.backend.servicerequest.tracking.dto;

/**
 * Cancellation shown on the customer's request page (US15).
 *
 * @param label  who cancelled, in words: « Annulée par vous » or « Annulée par le prestataire »
 * @param reason optional reason, or null
 */
public record CancellationView(String label, String reason) {
}
