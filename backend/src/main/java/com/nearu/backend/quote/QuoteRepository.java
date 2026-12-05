package com.nearu.backend.quote;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface QuoteRepository extends JpaRepository<Quote, UUID> {

    List<Quote> findByProfessionalIdOrderByCreatedAtDesc(UUID professionalId);

    /** True if the request already has a quote with this status (the DB allows one PENDING quote per request). */
    boolean existsByRequestIdAndStatus(UUID requestId, QuoteStatus status);

}