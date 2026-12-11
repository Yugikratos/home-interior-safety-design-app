package com.homeinterior.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.homeinterior.config.AppProperties;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;

/** Plain unit tests for token issuing and validation, no Spring context needed. */
class JwtServiceTests {
    private static final String SECRET = "unit-test-secret-key-that-is-long-enough-for-hmac";

    private JwtService service(String secret, long expirationMs) {
        AppProperties properties = new AppProperties();
        properties.setJwtSecret(secret);
        properties.setJwtExpirationMs(expirationMs);
        JwtService service = new JwtService(properties);
        service.validateSecret();
        return service;
    }

    private UserDetails user(String email) {
        return new User(email, "irrelevant", List.of());
    }

    @Test
    void issuedTokenRoundTripsSubjectAndIsValid() {
        JwtService jwt = service(SECRET, 60_000);
        String token = jwt.generateToken(user("alice@example.com"));

        assertThat(jwt.extractUsername(token)).isEqualTo("alice@example.com");
        assertThat(jwt.isValid(token, user("alice@example.com"))).isTrue();
        assertThat(jwt.isValid(token, user("bob@example.com"))).isFalse();
    }

    @Test
    void tokenSignedWithDifferentSecretIsRejected() {
        String foreign = service("another-secret-key-that-is-also-long-enough", 60_000)
                .generateToken(user("alice@example.com"));

        assertThatThrownBy(() -> service(SECRET, 60_000).extractUsername(foreign))
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    void expiredTokenIsRejected() {
        JwtService jwt = service(SECRET, -1_000);
        String token = jwt.generateToken(user("alice@example.com"));

        assertThatThrownBy(() -> jwt.isValid(token, user("alice@example.com")))
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    void shortSecretFailsFastAtStartup() {
        assertThatThrownBy(() -> service("too-short", 60_000))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");
    }
}
