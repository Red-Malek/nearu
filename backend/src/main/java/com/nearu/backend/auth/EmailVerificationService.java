package com.nearu.backend.auth;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

import com.nearu.backend.common.error.ApiException;

/**
 * US01 rule: a user whose email is not confirmed cannot send a request (customer)
 * or a quote (professional). Called at the start of those two endpoints.
 */
@Service
public class EmailVerificationService {

    static final String NOT_VERIFIED_MESSAGE =
            "Confirmez votre adresse e-mail avant d'envoyer une demande ou un devis. "
                    + "Cliquez sur le lien reçu par e-mail lors de votre inscription.";

    private final SupabaseUserClient supabaseUserClient;

    public EmailVerificationService(SupabaseUserClient supabaseUserClient) {
        this.supabaseUserClient = supabaseUserClient;
    }

    /** Throws 403 if the email of the connected user is not confirmed in Supabase. */
    public void requireVerifiedEmail(Jwt jwt) {
        if (supabaseUserClient.fetchEmailConfirmedAt(jwt.getTokenValue()).isEmpty()) {
            throw ApiException.forbidden(NOT_VERIFIED_MESSAGE);
        }
    }
}
