package com.vyroflix.common.security;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.ECKeyGenerator;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;

/** Supabase projects sign with ES256 (current default) or RS256; the decoder must accept both. */
class JwtDecoderAlgorithmsTest {

    private static final String ISSUER = "https://project.supabase.co/auth/v1";

    private static HttpServer jwksServer;
    private static ECKey ecKey;
    private static RSAKey rsaKey;
    private static JwtDecoder decoder;

    @BeforeAll
    static void startJwksServer() throws Exception {
        ecKey = new ECKeyGenerator(Curve.P_256).keyID("ec-1").generate();
        rsaKey = new RSAKeyGenerator(2048).keyID("rsa-1").generate();
        byte[] jwks = new JWKSet(java.util.List.of(ecKey.toPublicJWK(), rsaKey.toPublicJWK()))
                .toString().getBytes(StandardCharsets.UTF_8);

        jwksServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        jwksServer.createContext("/jwks", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, jwks.length);
            exchange.getResponseBody().write(jwks);
            exchange.close();
        });
        jwksServer.start();

        SecurityProperties properties = new SecurityProperties();
        properties.setJwksUri("http://127.0.0.1:" + jwksServer.getAddress().getPort() + "/jwks");
        properties.setIssuer(ISSUER);
        decoder = new JwtSecurityConfig().jwtDecoder(properties);
    }

    @AfterAll
    static void stopJwksServer() {
        jwksServer.stop(0);
    }

    @Test
    @DisplayName("Accepts a token signed with ES256")
    void acceptsEs256() throws Exception {
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.ES256).keyID("ec-1").type(JOSEObjectType.JWT).build(), claims());
        jwt.sign(new ECDSASigner(ecKey));

        Jwt decoded = decoder.decode(jwt.serialize());

        assertThat(decoded.getSubject()).isEqualTo("user-1");
    }

    @Test
    @DisplayName("Accepts a token signed with RS256")
    void acceptsRs256() throws Exception {
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("rsa-1").type(JOSEObjectType.JWT).build(), claims());
        jwt.sign(new RSASSASigner(rsaKey));

        Jwt decoded = decoder.decode(jwt.serialize());

        assertThat(decoded.getSubject()).isEqualTo("user-1");
    }

    private static JWTClaimsSet claims() {
        return new JWTClaimsSet.Builder()
                .subject("user-1")
                .issuer(ISSUER)
                .audience("authenticated")
                .expirationTime(Date.from(Instant.now().plusSeconds(300)))
                .build();
    }
}
