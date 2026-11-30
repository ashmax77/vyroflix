package com.vyroflix.common.security;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SupabaseJwtValidatorsTest {

    private static final String ISSUER = "https://project.supabase.co/auth/v1";
    private static final String AUDIENCE = "authenticated";

    private static KeyPair keyPair;
    private static NimbusJwtDecoder decoder;

    @BeforeAll
    static void setUp() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        keyPair = generator.generateKeyPair();
        decoder = NimbusJwtDecoder.withPublicKey((RSAPublicKey) keyPair.getPublic()).build();
        decoder.setJwtValidator(SupabaseJwtValidators.create(ISSUER, AUDIENCE));
    }

    @Test
    @DisplayName("Accepts a token signed by the trusted key with the expected issuer and audience")
    void acceptsValidToken() throws Exception {
        Jwt jwt = decoder.decode(sign(ISSUER, AUDIENCE, Instant.now().plusSeconds(300)));

        assertThat(jwt.getSubject()).isEqualTo("user-1");
    }

    @Test
    @DisplayName("Rejects a token issued by another Supabase project")
    void rejectsWrongIssuer() throws Exception {
        String token = sign("https://other-project.supabase.co/auth/v1", AUDIENCE, Instant.now().plusSeconds(300));

        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    @DisplayName("Rejects a token minted for a different audience")
    void rejectsWrongAudience() throws Exception {
        String token = sign(ISSUER, "anon", Instant.now().plusSeconds(300));

        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    @DisplayName("Rejects an expired token")
    void rejectsExpiredToken() throws Exception {
        String token = sign(ISSUER, AUDIENCE, Instant.now().minusSeconds(600));

        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    @DisplayName("Requires an issuer so tokens from any project are never trusted")
    void requiresIssuer() {
        assertThatThrownBy(() -> SupabaseJwtValidators.create(" ", AUDIENCE))
                .isInstanceOf(IllegalStateException.class);
    }

    private static String sign(String issuer, String audience, Instant expiresAt) throws Exception {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject("user-1")
                .issuer(issuer)
                .audience(audience)
                .issueTime(Date.from(expiresAt.minusSeconds(3600)))
                .expirationTime(Date.from(expiresAt))
                .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims);
        jwt.sign(new RSASSASigner((RSAPrivateKey) keyPair.getPrivate()));
        return jwt.serialize();
    }
}
