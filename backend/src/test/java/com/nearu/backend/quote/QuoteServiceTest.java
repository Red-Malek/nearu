package com.nearu.backend.quote;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.nearu.backend.common.error.ApiException;
import com.nearu.backend.servicerequest.ServiceRequest;
import com.nearu.backend.servicerequest.ServiceRequestRepository;

@ExtendWith(MockitoExtension.class)
class QuoteServiceTest {

    private static final UUID REQUEST = UUID.randomUUID();
    private static final UUID PROFESSIONAL = UUID.randomUUID();

    @Mock
    private QuoteRepository quoteRepository;

    @Mock
    private ServiceRequestRepository serviceRequestRepository;

    @Mock
    private ServiceRequest request;

    @InjectMocks
    private QuoteService service;

    @Test
    void secondQuoteWhileOneIsPendingIsRefusedWithAClearMessage() {
        when(serviceRequestRepository.findById(REQUEST)).thenReturn(Optional.of(request));
        when(request.getProfessionalId()).thenReturn(PROFESSIONAL);
        when(quoteRepository.existsByRequestIdAndStatus(REQUEST, QuoteStatus.PENDING)).thenReturn(true);

        assertThatThrownBy(() -> service.create(PROFESSIONAL, REQUEST, validInput()))
            .isInstanceOfSatisfying(ApiException.class, ex -> {
                assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                assertThat(ex.getMessage()).contains("déjà en attente");
            });
        verify(request, never()).addQuote();
        verify(quoteRepository, never()).save(any());
    }

    private static CreateQuoteRequest validInput() {
        Instant start = Instant.now().plus(Duration.ofDays(1));
        return new CreateQuoteRequest(new BigDecimal("40"), start, 45, start.plus(Duration.ofDays(1)));
    }
}
