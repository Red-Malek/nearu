package com.nearu.backend.auth;

import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.nearu.backend.common.error.ApiException;
import com.nearu.backend.config.SupabaseProperties;

/**
 * Asks Supabase Auth for the current user's account ({@code GET /auth/v1/user}).
 * <p>
 * Used for the email verification rule: the access token does not contain a trustworthy
 * "email confirmed" claim ({@code user_metadata} can be edited by the user), so we ask
 * Supabase directly with the user's own token and the public anon key. No secret key needed.
 */
@Component
public class SupabaseUserClient {

    private static final Logger log = LoggerFactory.getLogger(SupabaseUserClient.class);

    private final SupabaseProperties properties;

    private final RestClient restClient;

    public SupabaseUserClient(SupabaseProperties properties) {
        this.properties = properties;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(5_000);
        requestFactory.setReadTimeout(5_000);
        this.restClient = RestClient.builder().requestFactory(requestFactory).build();
    }

    /**
     * Returns the {@code email_confirmed_at} value of the account, or empty if the email
     * has not been confirmed yet. Throws an ApiException (503) if Supabase cannot answer.
     */
    public Optional<String> fetchEmailConfirmedAt(String accessToken) {
        try {
            Map<?, ?> account = restClient.get()
                .uri(properties.baseUrl() + "/auth/v1/user")
                .header("apikey", properties.anonKey())
                .header("Authorization", "Bearer " + accessToken)
                .retrieve()
                .body(Map.class);
            Object confirmedAt = account == null ? null : account.get("email_confirmed_at");
            return confirmedAt == null || confirmedAt.toString().isBlank() ? Optional.empty()
                    : Optional.of(confirmedAt.toString());
        }
        catch (RestClientException ex) {
            log.error("Unable to read the Supabase account (GET /auth/v1/user): {}", ex.getMessage());
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Impossible de vérifier votre adresse e-mail pour le moment. Réessayez dans quelques instants.");
        }
    }
}
