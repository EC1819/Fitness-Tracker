package com.manny.fitness.oauth;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.RSAKey;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtAudienceValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.OAuth2ProtectedResourceMetadata;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;

// The resource server: the half of OAuth that owns the data (/mcp) and checks the token of every call.
// /api isn't in here. It stays in SecurityConfig, which only knows the JWT_SECRET and so refuses OAuth tokens.
@Configuration
public class McpSecurityConfig {

    private final OAuthProperties oauth;

    public McpSecurityConfig(OAuthProperties oauth) {
        this.oauth = oauth;
    }

    // Chain 3. The jwtDecoder parameter is the one from SecurityConfig, for the app's own login token.
    @Bean
    @Order(3)
    public SecurityFilterChain mcpFilterChain(HttpSecurity http, JwtDecoder jwtDecoder, RSAKey signingKey)
            throws Exception {
        BearerTokenAuthenticationEntryPoint unauthorized = unauthorized();
        JwtDecoder bothKinds = new McpTokenDecoder(oauthTokenDecoder(signingKey), jwtDecoder);
        http
                .securityMatcher("/mcp/**", "/.well-known/oauth-protected-resource/**")
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                .oauth2ResourceServer(server -> server
                        .jwt(jwt -> jwt.decoder(bothKinds))
                        .authenticationEntryPoint(unauthorized)
                        .protectedResourceMetadata(metadata ->
                                metadata.protectedResourceMetadataCustomizer(this::describeResource)))
                .exceptionHandling(exception -> exception.authenticationEntryPoint(unauthorized));

        return http.build();
    }

    // A 401 with the header WWW-Authenticate: Bearer resource_metadata="...". Claude follows that address to find out
    // where to sign in, so this header is what starts the whole flow.
    private BearerTokenAuthenticationEntryPoint unauthorized() {
        BearerTokenAuthenticationEntryPoint entryPoint = new BearerTokenAuthenticationEntryPoint();
        entryPoint.setResourceMetadataParameterResolver(request -> oauth.resourceMetadataUrl());
        return entryPoint;
    }

    // /.well-known/oauth-protected-resource/mcp: "I am /mcp, and this server hands out my tokens".
    private void describeResource(OAuth2ProtectedResourceMetadata.Builder metadata) {
        metadata
                .resource(oauth.resource())
                .resourceName("Fitness Tracker")
                .authorizationServer(oauth.issuerUrl())
                .scope(OAuthProperties.SCOPE)
                .tlsClientCertificateBoundAccessTokens(false);
    }

    // Checks the signature, the dates, who made the token (issuer) and who it is for (audience).
    private JwtDecoder oauthTokenDecoder(RSAKey signingKey) throws JOSEException {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(signingKey.toRSAPublicKey()).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithValidators(
                new JwtIssuerValidator(oauth.issuerUrl()), new JwtAudienceValidator(oauth.resource())));
        return decoder;
    }
}
