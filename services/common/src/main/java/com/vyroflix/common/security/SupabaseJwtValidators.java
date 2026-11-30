package com.vyroflix.common.security;

import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;

import java.util.Collection;

/**
 * Builds the token validator shared by the servlet services and the reactive API Gateway, so both
 * reject tokens from another Supabase project or minted for another audience, not only bad signatures.
 */
public final class SupabaseJwtValidators {

    private SupabaseJwtValidators() {
    }

    /**
     * @param issuer   expected {@code iss}, e.g. {@code https://<project>.supabase.co/auth/v1}; required
     * @param audience expected {@code aud} entry; skipped when blank
     * @throws IllegalStateException when the issuer is missing
     */
    public static OAuth2TokenValidator<Jwt> create(String issuer, String audience) {
        if (issuer == null || issuer.isBlank()) {
            throw new IllegalStateException(
                    "vyroflix.security.issuer must be set whenever JWT validation is configured");
        }
        OAuth2TokenValidator<Jwt> withIssuer = JwtValidators.createDefaultWithIssuer(issuer);
        if (audience == null || audience.isBlank()) {
            return withIssuer;
        }
        OAuth2TokenValidator<Jwt> withAudience = new JwtClaimValidator<Collection<String>>(
                JwtClaimNames.AUD, aud -> aud != null && aud.contains(audience));
        return new DelegatingOAuth2TokenValidator<>(withIssuer, withAudience);
    }
}
