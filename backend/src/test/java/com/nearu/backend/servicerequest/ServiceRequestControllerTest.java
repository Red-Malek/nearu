package com.nearu.backend.servicerequest;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jwt.Jwt;

import com.nearu.backend.auth.EmailVerificationService;
import com.nearu.backend.common.error.ApiException;
import com.nearu.backend.quote.CreateQuoteRequest;
import com.nearu.backend.quote.QuoteController;
import com.nearu.backend.quote.QuoteService;
import com.nearu.backend.servicerequest.dto.CreateServiceRequestRequest;

/** US01: nothing is created when the email of the connected user is not confirmed. */
@ExtendWith(MockitoExtension.class)
class ServiceRequestControllerTest {

    @Mock
    private ServiceRequestService serviceRequestService;

    @Mock
    private QuoteService quoteService;

    @Mock
    private EmailVerificationService emailVerification;

    @Test
    void unverifiedCustomerCannotSendARequest() {
        Jwt jwt = jwt();
        doThrow(ApiException.forbidden("not verified")).when(emailVerification).requireVerifiedEmail(jwt);
        ServiceRequestController controller = new ServiceRequestController(serviceRequestService, emailVerification);

        assertThatThrownBy(() -> controller.create(jwt, mock(CreateServiceRequestRequest.class)))
            .isInstanceOf(ApiException.class);
        verify(serviceRequestService, never()).create(any(), any());
    }

    @Test
    void unverifiedProfessionalCannotSendAQuote() {
        Jwt jwt = jwt();
        doThrow(ApiException.forbidden("not verified")).when(emailVerification).requireVerifiedEmail(jwt);
        QuoteController controller = new QuoteController(quoteService, emailVerification);

        assertThatThrownBy(() -> controller.create(jwt, UUID.randomUUID(), mock(CreateQuoteRequest.class)))
            .isInstanceOf(ApiException.class);
        verify(quoteService, never()).create(any(), any(), any());
    }

    private static Jwt jwt() {
        return Jwt.withTokenValue("access-token")
            .header("alg", "ES256")
            .subject("8f14e45f-ceea-467f-a8f0-3d1b2c3a4b5c")
            .issuedAt(Instant.now())
            .expiresAt(Instant.now().plusSeconds(3600))
            .build();
    }
}
