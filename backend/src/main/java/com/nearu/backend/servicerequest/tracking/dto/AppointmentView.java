package com.nearu.backend.servicerequest.tracking.dto;

import java.time.Instant;

/**
 * Appointment shown on the customer's request page (US11).
 *
 * @param label      status in words (never shown by color alone)
 * @param canRespond true while the slot is only proposed: the customer can confirm or decline it
 */
public record AppointmentView(Instant start, Instant end, String label, boolean canRespond) {
}
