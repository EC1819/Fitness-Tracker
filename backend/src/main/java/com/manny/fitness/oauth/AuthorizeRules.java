package com.manny.fitness.oauth;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationContext;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationException;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationToken;

import java.util.Set;
import java.util.function.Consumer;

// Checks the address that starts a sign-in, before the sign-in page is shown. Spring checks the client id and PKCE.
record AuthorizeRules(String resource) implements Consumer<OAuth2AuthorizationCodeRequestAuthenticationContext> {

    @Override
    public void accept(OAuth2AuthorizationCodeRequestAuthenticationContext context) {
        OAuth2AuthorizationCodeRequestAuthenticationToken request = context.getAuthentication();

        // With a wrong redirect address the browser must not be sent there, not even with an error.
        // Passing null instead of the request makes Spring answer with a plain 400.
        if (!RedirectUris.isRegistered(request.getRedirectUri(), context.getRegisteredClient().getRedirectUris())) {
            throw error(OAuth2ErrorCodes.INVALID_REQUEST, "This redirect_uri is not registered", null);
        }

        // From here on the address is known to be Claude's, so Claude gets to see the error.
        if (!request.getScopes().equals(Set.of(OAuthProperties.SCOPE))) {
            throw error(OAuth2ErrorCodes.INVALID_SCOPE, "The scope must be " + OAuthProperties.SCOPE, request);
        }

        // "resource" says which server the token is for. It's optional here, because every token is for /mcp anyway.
        Object requested = request.getAdditionalParameters().get("resource");
        if (requested != null && !requested.equals(resource)) {
            throw error("invalid_target", "The resource must be " + resource, request);
        }
    }

    private static OAuth2AuthorizationCodeRequestAuthenticationException error(
            String code, String description, OAuth2AuthorizationCodeRequestAuthenticationToken request) {
        return new OAuth2AuthorizationCodeRequestAuthenticationException(
                new OAuth2Error(code, description, null), request);
    }
}
