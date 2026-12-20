package com.manny.fitness.oauth;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.RSAKey;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.util.Base64;

// Turns the text in OAUTH_SIGNING_KEY into a key pair. The private half signs tokens, the public half checks them.
final class SigningKey {

    private SigningKey() {
    }

    // Accepts the key as one line of Base64, or as a PEM file with its BEGIN and END lines.
    static RSAKey parse(String text) {
        try {
            String base64 = text.replaceAll("-----[A-Z ]+-----", "").replaceAll("\\s", "");
            KeyFactory rsa = KeyFactory.getInstance("RSA");
            RSAPrivateCrtKey privateKey = (RSAPrivateCrtKey) rsa.generatePrivate(
                    new PKCS8EncodedKeySpec(Base64.getDecoder().decode(base64)));
            // An RSA private key also contains the two numbers of the public key, so one variable is enough.
            RSAPublicKey publicKey = (RSAPublicKey) rsa.generatePublic(
                    new RSAPublicKeySpec(privateKey.getModulus(), privateKey.getPublicExponent()));
            // The key's id is calculated from the key itself, so it is the same after every restart.
            return new RSAKey.Builder(publicKey).privateKey(privateKey).keyIDFromThumbprint().build();
        } catch (GeneralSecurityException | IllegalArgumentException | JOSEException e) {
            // The cause is left out on purpose: nothing about the key should reach the log.
            throw new IllegalStateException("OAUTH_SIGNING_KEY is missing or is not an RSA private key in PKCS#8 format");
        }
    }
}
