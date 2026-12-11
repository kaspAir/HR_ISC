package org.teampulse.web;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** B-002: Nur Tokens des konfigurierten Ausstellers mit richtiger Zielgruppe und gültiger Laufzeit werden akzeptiert. */
class TokenValidatorTest {

    static final String ISSUER = "http://localhost:8480/auth/realms/teampulse";
    final OAuth2TokenValidator<Jwt> validator = SecurityConfig.tokenValidator(ISSUER, "teampulse-api");

    private Jwt jwt(String issuer, List<String> aud, Instant exp) {
        return Jwt.withTokenValue("t").header("alg", "RS256").issuer(issuer).audience(aud).subject("s")
                .issuedAt(exp.minusSeconds(300)).expiresAt(exp).build();
    }

    @Test
    void gueltigesToken() {
        assertThat(validator.validate(jwt(ISSUER, List.of("teampulse-api", "account"), Instant.now().plusSeconds(60))).hasErrors()).isFalse();
    }

    @Test
    void fremderAusstellerAbgelehnt() {
        assertThat(validator.validate(jwt("http://anderer-idp/realms/teampulse", List.of("teampulse-api"), Instant.now().plusSeconds(60))).hasErrors()).isTrue();
    }

    @Test
    void falscheZielgruppeAbgelehnt() {
        assertThat(validator.validate(jwt(ISSUER, List.of("account"), Instant.now().plusSeconds(60))).hasErrors()).isTrue();
    }

    @Test
    void abgelaufenesTokenAbgelehnt() {
        assertThat(validator.validate(jwt(ISSUER, List.of("teampulse-api"), Instant.now().minusSeconds(600))).hasErrors()).isTrue();
    }
}
