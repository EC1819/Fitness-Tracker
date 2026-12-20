package com.manny.fitness.oauth;

import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.server.authorization.OAuth2ClientRegistration;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2ClientRegistrationAuthenticationContext;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2ClientRegistrationAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;
import org.springframework.security.oauth2.server.authorization.settings.TokenSettings;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

// Dynamic client registration: an app that has never been here before introduces itself and gets a client id.
// Anyone on the internet can call it, so the app only chooses its name and its redirect addresses. I decide the rest.
final class RegistrationRules {

    private static final int MAX_REDIRECT_URIS = 5;
    private static final int MAX_NAME_LENGTH = 100;

    private RegistrationRules() {
    }

    static void check(OAuth2ClientRegistrationAuthenticationContext context) {
        OAuth2ClientRegistrationAuthenticationToken request = context.getAuthentication();
        List<String> uris = request.getClientRegistration().getRedirectUris();
        if (uris == null || uris.isEmpty() || uris.size() > MAX_REDIRECT_URIS
                || !uris.stream().allMatch(RedirectUris::isAllowed)) {
            throw new OAuth2AuthenticationException(new OAuth2Error(OAuth2ErrorCodes.INVALID_REDIRECT_URI,
                    "Only Claude's callback address and http://localhost or http://127.0.0.1 with /callback are allowed",
                    null));
        }
    }

    static RegisteredClient toClient(OAuth2ClientRegistration request) {
        return RegisteredClient.withId(UUID.randomUUID().toString())
                .clientId(UUID.randomUUID().toString())
                .clientIdIssuedAt(Instant.now())
                .clientName(name(request.getClientName()))
                // A "public" client has no password of its own, because an app on a laptop can't keep one secret.
                // PKCE (requireProofKey) protects the code instead.
                .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .authorizationGrantType(AuthorizationGrantType.REFRESH_TOKEN)
                .redirectUris(uris -> uris.addAll(request.getRedirectUris()))
                .scope(OAuthProperties.SCOPE)
                .clientSettings(ClientSettings.builder()
                        .requireProofKey(true)
                        .requireAuthorizationConsent(true)
                        .build())
                .tokenSettings(TokenSettings.builder()
                        .accessTokenTimeToLive(Duration.ofHours(1))
                        .refreshTokenTimeToLive(Duration.ofDays(30))
                        .reuseRefreshTokens(false) // rotation: each refresh token works once
                        .build())
                .build();
    }

    private static String name(String requested) {
        if (!StringUtils.hasText(requested)) {
            return "An app without a name";
        }
        return requested.length() > MAX_NAME_LENGTH ? requested.substring(0, MAX_NAME_LENGTH) : requested;
    }
}
