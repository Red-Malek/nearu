package com.nearu.backend.servicerequest.tracking.dto;

import java.time.Instant;

/** Review left by the customer on a completed request (US13). */
public record ReviewView(int rating, String comment, Instant createdAt) {
}
