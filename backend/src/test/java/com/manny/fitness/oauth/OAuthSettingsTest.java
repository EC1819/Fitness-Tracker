package com.manny.fitness.oauth;

import com.nimbusds.jose.jwk.RSAKey;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.security.KeyPairGenerator;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

// The two settings a deploy can get wrong: the address and the signing key.
class OAuthSettingsTest {

    @Test
    void theAddressesAreBuiltFromTheIssuer() {
        OAuthProperties oauth = new OAuthProperties("https://my-backend.onrender.com", "unused");

        assertEquals("https://my-backend.onrender.com/mcp", oauth.resource());
        assertEquals("https://my-backend.onrender.com/.well-known/oauth-protected-resource/mcp",
                oauth.resourceMetadataUrl());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "my-backend.onrender.com", "https://my-backend.onrender.com/",
            "https://my-backend.onrender.com/mcp"})
    void anIssuerThatIsNotJustAnAddressStopsTheApp(String issuer) {
        assertThrows(IllegalArgumentException.class, () -> new OAuthProperties(issuer, "unused"));
    }

    @Test
    void theSameKeyTextGivesTheSameKeyAndId() throws Exception {
        String text = newKey();

        RSAKey first = SigningKey.parse(text);
        RSAKey afterARestart = SigningKey.parse(text);

        assertEquals(first, afterARestart);
        assertEquals(first.getKeyID(), afterARestart.getKeyID());
    }

    @Test
    void aPemFileIsTheSameKeyAsItsBase64() throws Exception {
        String text = newKey();
        String pem = "-----BEGIN PRIVATE KEY-----\r\n" + text.replaceAll("(.{64})", "$1\r\n")
                + "\r\n-----END PRIVATE KEY-----\r\n";

        assertEquals(SigningKey.parse(text), SigningKey.parse(pem));
    }

    @Test
    void aBadKeyIsRefusedWithoutShowingIt() {
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> SigningKey.parse("bm90LWEta2V5"));

        assertFalse(error.getMessage().contains("bm90LWEta2V5"));
    }

    private static String newKey() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        return Base64.getEncoder().encodeToString(generator.generateKeyPair().getPrivate().getEncoded());
    }
}
