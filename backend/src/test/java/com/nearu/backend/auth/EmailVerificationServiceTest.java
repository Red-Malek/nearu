package com.nearu.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;

import com.nearu.backend.common.error.ApiException;

@ExtendWith(MockitoExtension.class)
class EmailVerificationServiceTest {

    private static final String TOKEN = "access-token";

    @Mock
    private SupabaseUserClient supabaseUserClient;

    private EmailVerificationService service;

    @BeforeEach
    void setUp() {
        service = new EmailVerificationService(supabaseUserClient);
    }

    @Test
    void verifiedEmailIsAllowed() {
        when(supabaseUserClient.fetchEmailConfirmedAt(TOKEN)).thenReturn(Optional.of("2026-12-04T10:00:00Z"));

        assertThatCode(() -> service.requireVerifiedEmail(jwt())).doesNotThrowAnyException();
    }

    @Test
    void unverifiedEmailIsRefusedWith403() {
        when(supabaseUserClient.fetchEmailConfirmedAt(TOKEN)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.requireVerifiedEmail(jwt()))
            .isInstanceOfSatisfying(ApiException.class, ex -> {
                assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                assertThat(ex.getMessage())
                    .isEqualTo(EmailVerificationService.NOT_VERIFIED_MESSAGE);
            });
    }

    @Test
    void supabaseErrorIsNotTreatedAsVerified() {
        when(supabaseUserClient.fetchEmailConfirmedAt(TOKEN))
            .thenThrow(new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Supabase indisponible"));

        assertThatThrownBy(() -> service.requireVerifiedEmail(jwt()))
            .isInstanceOfSatisfying(ApiException.class,
                    ex -> assertThat(ex.getStatus())
                        .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    static Jwt jwt() {
        return Jwt.withTokenValue(TOKEN)
            .header("alg", "ES256")
            .subject("8f14e45f-ceea-467f-a8f0-3d1b2c3a4b5c")
            .issuedAt(Instant.now())
            .expiresAt(Instant.now().plusSeconds(3600))
            .build();
    }
}
