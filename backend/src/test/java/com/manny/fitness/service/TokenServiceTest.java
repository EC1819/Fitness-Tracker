package com.manny.fitness.service;

import com.manny.fitness.config.AuthProperties;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import javax.crypto.spec.SecretKeySpec;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TokenServiceTest {

    private static final String SECRET = Base64.getEncoder().encodeToString("a-32-byte-test-secret-key-value!".getBytes());

    @Test
    void generatedTokenHasUsernameAsSubjectAndIsValidForTheMatchingDecoder() {
        TokenService tokenService = new TokenService(new AuthProperties("manny", "unused-hash", SECRET, 7));

        String token = tokenService.generateToken("manny");
        Jwt decoded = decoderFor(SECRET).decode(token);

        assertEquals("manny", decoded.getSubject());
    }

    @Test
    void expiredTokenIsRejectedByTheDecoder() {
        TokenService tokenService = new TokenService(new AuthProperties("manny", "unused-hash", SECRET, -1));
        JwtDecoder decoder = decoderFor(SECRET);

        String token = tokenService.generateToken("manny");

        assertThrows(JwtException.class, () -> decoder.decode(token));
    }

    @Test
    void tokenSignedWithADifferentSecretIsRejected() {
        TokenService tokenService = new TokenService(new AuthProperties("manny", "unused-hash", SECRET, 7));
        String otherSecret = Base64.getEncoder().encodeToString("a-different-32-byte-secret-value".getBytes());
        JwtDecoder decoder = decoderFor(otherSecret);

        String token = tokenService.generateToken("manny");

        assertThrows(JwtException.class, () -> decoder.decode(token));
    }

    private JwtDecoder decoderFor(String base64Secret) {
        byte[] keyBytes = Base64.getDecoder().decode(base64Secret);
        SecretKeySpec key = new SecretKeySpec(keyBytes, "HmacSHA256");
        return NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
    }
}
