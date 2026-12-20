package com.manny.fitness.oauth;

import org.springframework.boot.context.properties.ConfigurationProperties;

// The app.oauth settings. issuerUrl is this server's public address, signingKey is the RSA key that signs the tokens.
@ConfigurationProperties("app.oauth")
public record OAuthProperties(String issuerUrl, String signingKey) {

    // The only permission a client can ask for: using the tools at /mcp.
    public static final String SCOPE = "fitness";

    // Claude compares addresses letter by letter, so a slash at the end would break the sign-in. Better to not start.
    public OAuthProperties {
        if (issuerUrl == null || !issuerUrl.matches("https?://[^/?#\\s]+")) {
            throw new IllegalArgumentException("APP_ISSUER_URL must be only the address, with no path and no slash "
                    + "at the end, like https://my-backend.onrender.com");
        }
    }

    // The address I type into Claude. Every OAuth token says it is for this address (its "audience").
    public String resource() {
        return issuerUrl + "/mcp";
    }

    // Where a client that gets a 401 from /mcp can read who hands out the tokens.
    public String resourceMetadataUrl() {
        return issuerUrl + "/.well-known/oauth-protected-resource/mcp";
    }
}
