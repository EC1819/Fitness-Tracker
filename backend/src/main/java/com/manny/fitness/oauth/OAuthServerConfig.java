package com.manny.fitness.oauth;

import com.manny.fitness.config.AuthProperties;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.keygen.Base64StringKeyGenerator;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.security.oauth2.core.OAuth2Token;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationServerMetadata;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationProvider;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2ClientRegistrationAuthenticationProvider;
import org.springframework.security.oauth2.server.authorization.client.JdbcRegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;
import org.springframework.security.oauth2.server.authorization.token.DelegatingOAuth2TokenGenerator;
import org.springframework.security.oauth2.server.authorization.token.JwtGenerator;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenGenerator;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;

import java.time.Instant;
import java.util.Base64;
import java.util.Collections;
import java.util.List;

// The authorization server: the half of OAuth that signs me in and hands out tokens. McpSecurityConfig is the other
// half, the resource server, which checks those tokens.
// A request goes through the first filter chain that matches it: @Order(1) and (2) here, (3) in McpSecurityConfig, and
// everything else through SecurityConfig, as before.
@Configuration
public class OAuthServerConfig {

    private static final PathPatternRequestMatcher.Builder PATH = PathPatternRequestMatcher.withDefaults();

    private final OAuthProperties oauth;

    public OAuthServerConfig(OAuthProperties oauth) {
        this.oauth = oauth;
    }

    // ---------- filter chains ----------

    // Chain 1: the addresses Claude calls (register, authorize, token, jwks) and the document that lists them.
    @Bean
    @Order(1)
    public SecurityFilterChain authorizationServerFilterChain(HttpSecurity http, RegisteredClientRepository clients)
            throws Exception {
        http
                .oauth2AuthorizationServer(server -> {
                    http.securityMatcher(server.getEndpointsMatcher());
                    server
                            .authorizationServerMetadataEndpoint(endpoint ->
                                    endpoint.authorizationServerMetadataCustomizer(this::describeServer))
                            .clientRegistrationEndpoint(endpoint -> endpoint
                                    .openRegistrationAllowed(true)
                                    .authenticationProviders(this::useMyRegistrationRules))
                            .authorizationEndpoint(endpoint -> endpoint
                                    .consentPage("/oauth2/consent")
                                    .authenticationProviders(this::useMyAuthorizeRules))
                            .clientAuthentication(client -> client
                                    .authenticationConverter(new PublicClientRefreshConverter())
                                    .authenticationProvider(new PublicClientRefreshProvider(clients)));
                })
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/oauth2/register").permitAll()
                        // Spring opens these two as well, but this server doesn't offer them.
                        .requestMatchers("/oauth2/introspect", "/oauth2/revoke").denyAll()
                        .anyRequest().authenticated())
                // Not signed in yet? The browser goes to the sign-in page, and comes back here afterwards.
                .exceptionHandling(exception -> exception.defaultAuthenticationEntryPointFor(
                        new LoginUrlAuthenticationEntryPoint("/login"),
                        PATH.matcher(HttpMethod.GET, "/oauth2/authorize")));

        return http.build();
    }

    // Chain 2: the pages I see. Spring makes the sign-in page. This is the only chain that starts a session, so the
    // browser is remembered between signing in and answering the consent page.
    @Bean
    @Order(2)
    public SecurityFilterChain signInFilterChain(HttpSecurity http) throws Exception {
        http
                .securityMatcher(new OrRequestMatcher(PATH.matcher("/login"), PATH.matcher("/default-ui.css"),
                        PATH.matcher("/oauth2/consent"), OAuthServerConfig::isErrorPageOfTheSignIn))
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .anyRequest().authenticated())
                .formLogin(Customizer.withDefaults());

        return http.build();
    }

    // After an error, Tomcat asks for /error inside the same request. SecurityConfig would answer that with a 401 and
    // hide the real status, such as the 400 for a wrong redirect address.
    private static boolean isErrorPageOfTheSignIn(HttpServletRequest request) {
        String failedPath = String.valueOf(request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI));
        return request.getDispatcherType() == DispatcherType.ERROR
                && (failedPath.startsWith("/oauth2/") || failedPath.equals("/login"));
    }

    private void useMyRegistrationRules(List<AuthenticationProvider> providers) {
        for (AuthenticationProvider provider : providers) {
            if (provider instanceof OAuth2ClientRegistrationAuthenticationProvider registration) {
                registration.setAuthenticationValidator(RegistrationRules::check);
                registration.setRegisteredClientConverter(RegistrationRules::toClient);
            }
        }
    }

    private void useMyAuthorizeRules(List<AuthenticationProvider> providers) {
        for (AuthenticationProvider provider : providers) {
            if (provider instanceof OAuth2AuthorizationCodeRequestAuthenticationProvider authorize) {
                authorize.setAuthenticationValidator(new AuthorizeRules(oauth.resource()));
            }
        }
    }

    // /.well-known/oauth-authorization-server: Claude reads here where to register, sign in and get tokens. Spring
    // lists everything it could do, so this cuts the list down to what this server allows.
    private void describeServer(OAuth2AuthorizationServerMetadata.Builder metadata) {
        metadata
                .scope(OAuthProperties.SCOPE)
                .tokenEndpointAuthenticationMethods(methods -> {
                    methods.clear();
                    methods.add(ClientAuthenticationMethod.NONE.getValue());
                })
                .grantTypes(grants -> {
                    grants.clear();
                    grants.add(AuthorizationGrantType.AUTHORIZATION_CODE.getValue());
                    grants.add(AuthorizationGrantType.REFRESH_TOKEN.getValue());
                })
                .claims(claims -> claims.keySet().removeIf(name -> name.startsWith("revocation_")
                        || name.startsWith("introspection_") || name.startsWith("dpop_") || name.startsWith("tls_")));
    }

    // ---------- who can sign in ----------

    // One user, with the same username and password hash as the app's own login.
    @Bean
    public UserDetailsService userDetailsService(AuthProperties auth) {
        return username -> {
            if (!username.equals(auth.username())) {
                throw new UsernameNotFoundException("Unknown user");
            }
            return User.withUsername(auth.username()).password(auth.passwordHash()).roles("USER").build();
        };
    }

    // ---------- what is remembered, in PostgreSQL (V5) ----------

    @Bean
    public RegisteredClientRepository registeredClientRepository(JdbcTemplate jdbc) {
        return new JdbcRegisteredClientRepository(jdbc);
    }

    @Bean
    public OAuth2AuthorizationService authorizationService(JdbcTemplate jdbc, RegisteredClientRepository clients) {
        return new JdbcOAuth2AuthorizationService(jdbc, clients);
    }

    @Bean
    public OAuth2AuthorizationConsentService consentService(JdbcTemplate jdbc, RegisteredClientRepository clients) {
        return new JdbcOAuth2AuthorizationConsentService(jdbc, clients);
    }

    // ---------- tokens ----------

    @Bean
    public AuthorizationServerSettings authorizationServerSettings() {
        return AuthorizationServerSettings.builder().issuer(oauth.issuerUrl()).build();
    }

    @Bean
    public RSAKey signingKey() {
        return SigningKey.parse(oauth.signingKey());
    }

    // The keys in the form Spring wants. /oauth2/jwks shows only the public half.
    @Bean
    public JWKSource<SecurityContext> jwkSource(RSAKey signingKey) {
        return new ImmutableJWKSet<>(new JWKSet(signingKey));
    }

    // Access tokens are JWTs that are only valid for /mcp. Refresh tokens are long random texts that are looked up in
    // the database. Spring's own generator gives public clients no refresh token. Giving them one is safe as long as
    // it is replaced at every use (RegistrationRules), which is also what Claude's docs ask for.
    @Bean
    public OAuth2TokenGenerator<OAuth2Token> tokenGenerator(JWKSource<SecurityContext> jwkSource) {
        JwtGenerator accessTokens = new JwtGenerator(new NimbusJwtEncoder(jwkSource));
        // Not List.of(): Spring saves the claims as JSON and only reads back the types it trusts. List.of() isn't one,
        // so the next refresh would fail with a 500.
        accessTokens.setJwtCustomizer(context ->
                context.getClaims().audience(Collections.singletonList(oauth.resource())));

        Base64StringKeyGenerator randomText = new Base64StringKeyGenerator(Base64.getUrlEncoder().withoutPadding(), 96);
        OAuth2TokenGenerator<OAuth2RefreshToken> refreshTokens = context -> {
            if (!OAuth2TokenType.REFRESH_TOKEN.equals(context.getTokenType())) {
                return null;
            }
            Instant now = Instant.now();
            return new OAuth2RefreshToken(randomText.generateKey(), now,
                    now.plus(context.getRegisteredClient().getTokenSettings().getRefreshTokenTimeToLive()));
        };

        return new DelegatingOAuth2TokenGenerator(accessTokens, refreshTokens);
    }
}
