package com.reservehub.gateway.security;

import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.security.SignatureException;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = Base64.getEncoder().encodeToString("a-very-secret-256-bit-test-key-value!!".getBytes());

    @Test
    void generatesAndParsesValidToken() {
        JwtService service = new JwtService(new JwtProperties(SECRET, 3600));
        String token = service.generateToken("alex@demo.internal", "Alex Rivera", "EMPLOYEE");

        JwtClaims claims = service.parseToken(token);

        assertThat(claims.email()).isEqualTo("alex@demo.internal");
        assertThat(claims.name()).isEqualTo("Alex Rivera");
        assertThat(claims.role()).isEqualTo("EMPLOYEE");
    }

    @Test
    void rejectsExpiredToken() {
        JwtService service = new JwtService(new JwtProperties(SECRET, -10));
        String token = service.generateToken("alex@demo.internal", "Alex Rivera", "EMPLOYEE");

        assertThatThrownBy(() -> service.parseToken(token)).isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    void rejectsTokenSignedWithDifferentSecret() {
        JwtService signer = new JwtService(new JwtProperties(SECRET, 3600));
        String token = signer.generateToken("alex@demo.internal", "Alex Rivera", "EMPLOYEE");

        String otherSecret = Base64.getEncoder().encodeToString("a-completely-different-secret-key-val".getBytes());
        JwtService verifier = new JwtService(new JwtProperties(otherSecret, 3600));

        assertThatThrownBy(() -> verifier.parseToken(token)).isInstanceOf(SignatureException.class);
    }
}
