package com.manny.fitness.oauth;

import com.manny.fitness.BackendApplication;
import com.manny.fitness.service.TokenService;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

// The whole OAuth flow as Claude and my browser do it: real HTTP on a real port, with a real PostgreSQL in its own
// throwaway schema (see WorkoutApiTest). A real port matters: MockMvc skips the step where Tomcat asks for /error, and
// that step used to turn a 400 into a 401. The app.auth values are dummy test-only values, not real secrets.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.flyway.default-schema=" + OAuthFlowTest.SCHEMA,
        "spring.jpa.properties.hibernate.default_schema=" + OAuthFlowTest.SCHEMA,
        "spring.datasource.hikari.connection-init-sql=SET search_path TO " + OAuthFlowTest.SCHEMA,
        "app.auth.username=" + OAuthFlowTest.USERNAME,
        "app.auth.jwt-secret=" + OAuthFlowTest.JWT_SECRET,
        "app.auth.token-days=1"
})
@DirtiesContext
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class OAuthFlowTest {

    static final String SCHEMA = "oauth_flow_test";
    static final String USERNAME = "test-user";
    static final String JWT_SECRET = "MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=";

    private static final String PASSWORD = "test-password";
    private static final String PASSWORD_HASH = new BCryptPasswordEncoder(4).encode(PASSWORD);

    // The address in the tokens comes from app.oauth.issuer-url, not from the random port this test runs on.
    private static final String ISSUER = "http://localhost:8080";
    private static final String RESOURCE = ISSUER + "/mcp";
    private static final String CLAUDE = "https://claude.ai/api/mcp/auth_callback";

    private static final String LIST_TOOLS = "{\"jsonrpc\": \"2.0\", \"id\": 1, \"method\": \"tools/list\"}";

    // PKCE: the client keeps the verifier to itself and sends only its hash, the challenge, to the authorize address.
    private static final String VERIFIER = "a-long-random-text-that-only-the-client-knows-0123456789";
    private static final String CHALLENGE = sha256(VERIFIER);

    @DynamicPropertySource
    static void passwordHash(DynamicPropertyRegistry registry) {
        registry.add("app.auth.password-hash", () -> PASSWORD_HASH);
    }

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private JsonMapper json;

    @Autowired
    private TokenService appTokens;

    @Autowired
    private RSAKey signingKey;

    private Http http;

    @BeforeEach
    void startClean() {
        jdbc.execute("TRUNCATE oauth2_registered_client, oauth2_authorization, oauth2_authorization_consent");
        http = new Http(port);
    }

    @AfterAll
    void dropSchema() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
    }

    // ---------- the flow ----------

    @Test
    void claudeSignsInOnceAndCanUseTheTools() throws Exception {
        String clientId = register("Claude", CLAUDE);

        // 1. Not signed in: the browser is sent to the sign-in page.
        HttpResponse<String> start = http.get(authorizeUrl(clientId, CLAUDE, Map.of()));
        assertEquals(302, start.statusCode());
        assertTrue(location(start).endsWith("/login"), location(start));

        // 2. After signing in, the consent page names the app and where I go next.
        HttpResponse<String> consent = signInUntilConsent(http, clientId, CLAUDE);
        assertTrue(consent.body().contains("<strong>Claude</strong>"), consent.body());
        assertTrue(consent.body().contains("<strong>claude.ai</strong>"), consent.body());
        assertFalse(consent.body().contains("program on this computer"), "the warning is only for loopback");

        // 3. Allow: back to Claude with a one-time code and Claude's own state.
        Map<String, String> callback = answer(http, consent, true, CLAUDE);
        assertEquals("claude-state", callback.get("state"));

        // 4. Claude swaps the code for tokens.
        HttpResponse<String> response = swapCode(http, clientId, callback.get("code"), CLAUDE, VERIFIER);
        assertEquals(200, response.statusCode(), response.body());
        JsonNode tokens = json.readTree(response.body());
        assertEquals("Bearer", tokens.get("token_type").asString());
        assertEquals(3600, tokens.get("expires_in").asInt(), 5);
        Duration refreshLifetime = Duration.between(Instant.now(), jdbc.queryForObject(
                "SELECT refresh_token_expires_at FROM oauth2_authorization", java.sql.Timestamp.class).toInstant());
        assertEquals(30 * 24, refreshLifetime.toHours(), 1);

        // 5. The token says who made it, who it is about and what it is for.
        Jwt token = NimbusJwtDecoder.withPublicKey(signingKey.toRSAPublicKey()).build()
                .decode(tokens.get("access_token").asString());
        assertEquals(ISSUER, token.getClaimAsString("iss"));
        assertEquals(USERNAME, token.getSubject());
        assertEquals(List.of(RESOURCE), token.getAudience());
        assertEquals(List.of("fitness"), token.getClaimAsStringList("scope"));

        // 6. And it opens the tools.
        HttpResponse<String> tools = http.mcp(tokens.get("access_token").asString());
        assertEquals(200, tools.statusCode());
        assertEquals(6, json.readTree(tools.body()).get("result").get("tools").size());
    }

    @Test
    void claudeCodeCanComeBackOnAnotherPort() throws Exception {
        String clientId = register("Claude Code", "http://localhost:3118/callback");
        String nextTime = "http://localhost:49152/callback";

        HttpResponse<String> consent = signInUntilConsent(http, clientId, nextTime);
        assertTrue(consent.body().contains("program on this computer"), "a loopback address gets a warning");

        String code = answer(http, consent, true, nextTime).get("code");
        assertEquals(200, swapCode(http, clientId, code, nextTime, VERIFIER).statusCode());
    }

    @Test
    void denyGivesClaudeNoCode() throws Exception {
        String clientId = register("Claude", CLAUDE);

        Map<String, String> callback = answer(http, signInUntilConsent(http, clientId, CLAUDE), false, CLAUDE);

        assertEquals("access_denied", callback.get("error"));
        assertNull(callback.get("code"));
        assertEquals(0, count("oauth2_authorization"));
        assertEquals(0, count("oauth2_authorization_consent"));
    }

    @Test
    void aWrongPasswordDoesNotSignIn() throws Exception {
        String clientId = register("Claude", CLAUDE);
        http.get(authorizeUrl(clientId, CLAUDE, Map.of()));

        HttpResponse<String> login = logIn(http, "wrong-password");

        assertTrue(location(login).endsWith("/login?error"), location(login));
        assertTrue(location(http.get(authorizeUrl(clientId, CLAUDE, Map.of()))).endsWith("/login"));
    }

    // ---------- registration ----------

    @Test
    void onlyClaudesRedirectAddressesCanRegister() throws Exception {
        for (String bad : List.of("https://evil.example/callback", "https://claude.ai/other",
                "http://localhost:3118/other")) {
            HttpResponse<String> response = http.postJson("/oauth2/register", registration("Claude", bad));

            assertEquals(400, response.statusCode(), bad);
            assertEquals("invalid_redirect_uri", json.readTree(response.body()).get("error").asString());
        }
        // One good address doesn't help a bad one in.
        String mixed = registration("Claude", CLAUDE).replace("[\"", "[\"https://evil.example/callback\", \"");
        assertEquals(400, http.postJson("/oauth2/register", mixed).statusCode());

        assertEquals(0, count("oauth2_registered_client"));
    }

    @Test
    void aClientOnlyChoosesItsNameAndAddress() throws Exception {
        // It asks for a password of its own, another grant and more permissions.
        String greedy = """
                {"client_name": "Greedy", "redirect_uris": ["%s"], "token_endpoint_auth_method": "client_secret_post",
                 "grant_types": ["authorization_code", "client_credentials"], "scope": "fitness admin"}""".formatted(CLAUDE);

        HttpResponse<String> response = http.postJson("/oauth2/register", greedy);

        assertEquals(201, response.statusCode(), response.body());
        JsonNode client = json.readTree(response.body());
        assertEquals("none", client.get("token_endpoint_auth_method").asString());
        assertEquals("fitness", client.get("scope").asString());
        assertNull(client.get("client_secret"));
        assertEquals("authorization_code,refresh_token", jdbc.queryForObject("SELECT string_agg(g, ',' ORDER BY g) FROM "
                + "oauth2_registered_client, unnest(string_to_array(authorization_grant_types, ',')) g", String.class));
    }

    @Test
    void aNameWithHtmlIsShownAsText() throws Exception {
        String clientId = register("<script>alert(1)</script>", CLAUDE);

        String page = signInUntilConsent(http, clientId, CLAUDE).body();

        assertTrue(page.contains("&lt;script&gt;"), page);
        assertFalse(page.contains("<script>"), page);
    }

    // ---------- requests that must fail ----------

    @Test
    void anUnregisteredRedirectAddressGetsA400AndNoRedirect() throws Exception {
        String clientId = register("Claude Code", "http://localhost:3118/callback");

        for (String bad : List.of("https://evil.example/callback", "http://localhost:3118/other", CLAUDE)) {
            HttpResponse<String> response = http.get(authorizeUrl(clientId, bad, Map.of()));

            assertEquals(400, response.statusCode(), bad);
            assertTrue(response.headers().firstValue("Location").isEmpty(), bad);
        }
    }

    @Test
    void theAuthorizeRequestNeedsPkceTheScopeAndTheRightResource() throws Exception {
        String clientId = register("Claude", CLAUDE);

        assertEquals("invalid_request", authorizeError(clientId, Map.of("code_challenge", "")));
        assertEquals("invalid_request", authorizeError(clientId, Map.of("code_challenge_method", "plain")));
        assertEquals("invalid_scope", authorizeError(clientId, Map.of("scope", "")));
        assertEquals("invalid_scope", authorizeError(clientId, Map.of("scope", "fitness admin")));
        assertEquals("invalid_target", authorizeError(clientId, Map.of("resource", "https://other.example/mcp")));
    }

    @Test
    void aCodeNeedsItsVerifierAndWorksOnce() throws Exception {
        String clientId = register("Claude", CLAUDE);
        String stolen = answer(http, signInUntilConsent(http, clientId, CLAUDE), true, CLAUDE).get("code");
        assertError(400, "invalid_grant", swapCode(http, clientId, stolen, CLAUDE, "someone-elses-guess"));

        String code = codeWithoutConsent(clientId);
        assertEquals(200, swapCode(http, clientId, code, CLAUDE, VERIFIER).statusCode());
        assertError(400, "invalid_grant", swapCode(http, clientId, code, CLAUDE, VERIFIER));
    }

    @Test
    void thereIsNoPasswordOrImplicitGrant() throws Exception {
        String clientId = register("Claude", CLAUDE);

        for (String grant : List.of("password", "client_credentials")) {
            HttpResponse<String> response = http.postForm("/oauth2/token", Map.of("grant_type", grant,
                    "client_id", clientId, "username", USERNAME, "password", PASSWORD));
            assertTrue(response.statusCode() == 400 || response.statusCode() == 401, grant + response.statusCode());
            assertFalse(response.body().contains("access_token"));
        }
        // The implicit grant would put the token itself in the address.
        HttpResponse<String> implicit = http.get(authorizeUrl(clientId, CLAUDE, Map.of("response_type", "token")));
        assertEquals(400, implicit.statusCode());
    }

    @Test
    void theEndpointsThisServerDoesNotOfferAreClosed() throws Exception {
        String clientId = register("Claude", CLAUDE);
        JsonNode tokens = tokens(clientId);

        for (String path : List.of("/oauth2/introspect", "/oauth2/revoke")) {
            // grant_type makes it look like a refresh, the one request a client may send with only its id.
            HttpResponse<String> response = new Http(port).postForm(path, Map.of("client_id", clientId,
                    "grant_type", "refresh_token", "token", tokens.get("refresh_token").asString()));
            assertEquals(403, response.statusCode(), path);
        }
        assertEquals(200, refresh(http, clientId, tokens).statusCode(), "the token wasn't revoked");
    }

    // Render talks HTTPS to the browser and plain HTTP to this app, and says so in a header.
    @Test
    void theSessionCookieIsOnlySentOverHttpsOnRender() throws Exception {
        String cookie = http.get("/login", "X-Forwarded-Proto", "https").headers().firstValue("Set-Cookie").orElseThrow();

        for (String part : List.of("Secure", "HttpOnly", "SameSite=Lax")) {
            assertTrue(cookie.contains(part), cookie);
        }
    }

    // ---------- refresh and restart ----------

    @Test
    void everyRefreshGivesANewPairAndTheOldRefreshTokenStopsWorking() throws Exception {
        String clientId = register("Claude", CLAUDE);
        JsonNode first = tokens(clientId);

        JsonNode second = json.readTree(refresh(http, clientId, first).body());

        assertNotEquals(first.get("refresh_token"), second.get("refresh_token"));
        assertNotEquals(first.get("access_token"), second.get("access_token"));
        assertEquals(200, http.mcp(second.get("access_token").asString()).statusCode());
        assertError(400, "invalid_grant", refresh(http, clientId, first));
        assertEquals(200, refresh(http, clientId, second).statusCode());
    }

    @Test
    void aRefreshTokenOnlyWorksForItsOwnClient() throws Exception {
        JsonNode tokens = tokens(register("Claude", CLAUDE));
        String other = register("Other", CLAUDE);

        assertError(400, "invalid_grant", refresh(http, other, tokens));
        assertError(401, "invalid_client", refresh(http, "not-registered", tokens));
    }

    @Test
    void tokensKeepWorkingAfterARestart() throws Exception {
        String clientId = register("Claude", CLAUDE);
        JsonNode before = tokens(clientId);

        // A second copy of the app that shares only the database and the settings with the first one.
        try (ConfigurableApplicationContext restarted = new SpringApplicationBuilder(BackendApplication.class).run(
                "--server.port=0",
                "--spring.flyway.default-schema=" + SCHEMA,
                "--spring.jpa.properties.hibernate.default_schema=" + SCHEMA,
                "--spring.datasource.hikari.connection-init-sql=SET search_path TO " + SCHEMA,
                "--app.auth.username=" + USERNAME,
                "--app.auth.password-hash=" + PASSWORD_HASH,
                "--app.auth.jwt-secret=" + JWT_SECRET,
                "--app.auth.token-days=1")) {
            assertNotSame(signingKey, restarted.getBean(RSAKey.class), "the key was read again");
            Http afterRestart = new Http(restarted.getEnvironment().getRequiredProperty("local.server.port", int.class));

            assertEquals(200, afterRestart.mcp(before.get("access_token").asString()).statusCode());
            HttpResponse<String> refreshed = refresh(afterRestart, clientId, before);
            assertEquals(200, refreshed.statusCode(), refreshed.body());
            assertEquals(200, afterRestart.mcp(
                    json.readTree(refreshed.body()).get("access_token").asString()).statusCode());
        }
    }

    // The two statements from docs/design-v2.md, for when I lose a device.
    @Test
    void deletingTheAuthorizationsEndsEverySignIn() throws Exception {
        String clientId = register("Claude", CLAUDE);
        JsonNode tokens = tokens(clientId);

        jdbc.execute("DELETE FROM oauth2_authorization");
        jdbc.execute("DELETE FROM oauth2_authorization_consent");

        assertError(400, "invalid_grant", refresh(http, clientId, tokens));
        // Claude can start again with the same client id, and I'm asked again.
        assertTrue(signInUntilConsent(new Http(port), clientId, CLAUDE).body().contains("Allow access?"));
    }

    // ---------- which token opens which door ----------

    @Test
    void mcpTakesBothKindsOfTokenAndTheApiOnlyTheAppsOwn() throws Exception {
        String oauthToken = tokens(register("Claude", CLAUDE)).get("access_token").asString();
        String appToken = appTokens.generateToken(USERNAME);

        assertEquals(200, http.mcp(oauthToken).statusCode());
        assertEquals(200, http.mcp(appToken).statusCode());

        assertEquals(401, http.get("/api/program", "Authorization", "Bearer " + oauthToken).statusCode());
        assertEquals(200, http.get("/api/program", "Authorization", "Bearer " + appToken).statusCode());
        // This browser is signed in on the sign-in page. That session must not open the API or the tools either.
        assertEquals(401, http.get("/api/program").statusCode());
        assertEquals(401, http.mcp(null).statusCode());
    }

    @Test
    void mcpChecksWhoMadeTheTokenAndWhoItIsFor() throws Exception {
        assertEquals(200, http.mcp(forge(signingKey, ISSUER, RESOURCE, 60)).statusCode(), "a good one, to compare");

        assertEquals(401, http.mcp(forge(signingKey, "https://other.example", RESOURCE, 60)).statusCode());
        assertEquals(401, http.mcp(forge(signingKey, ISSUER, "https://other.example/mcp", 60)).statusCode());
        assertEquals(401, http.mcp(forge(signingKey, ISSUER, RESOURCE, -120)).statusCode(), "expired");
        assertEquals(401, http.mcp(forge(strangersKey(), ISSUER, RESOURCE, 60)).statusCode());
    }

    // ---------- discovery ----------

    @Test
    void mcpWithoutATokenPointsToTheMetadata() throws Exception {
        String pointer = "resource_metadata=\"" + ISSUER + "/.well-known/oauth-protected-resource/mcp\"";

        HttpResponse<String> noToken = http.mcp(null);
        assertEquals(401, noToken.statusCode());
        assertEquals("Bearer " + pointer, noToken.headers().firstValue("WWW-Authenticate").orElseThrow());

        HttpResponse<String> badToken = http.mcp("not.a.token");
        assertEquals(401, badToken.statusCode());
        String header = badToken.headers().firstValue("WWW-Authenticate").orElseThrow();
        assertTrue(header.startsWith("Bearer error=\"invalid_token\"") && header.endsWith(pointer), header);
    }

    @Test
    void theResourceMetadataNamesMcpAndItsAuthorizationServer() throws Exception {
        for (String path : List.of("/.well-known/oauth-protected-resource/mcp", "/.well-known/oauth-protected-resource")) {
            JsonNode document = json.readTree(http.get(path).body());

            assertEquals(RESOURCE, document.get("resource").asString());
            assertEquals(json.readTree("[\"" + ISSUER + "\"]"), document.get("authorization_servers"));
            assertEquals(json.readTree("[\"fitness\"]"), document.get("scopes_supported"));
        }
    }

    @Test
    void theServerMetadataListsOnlyWhatIsAllowed() throws Exception {
        JsonNode document = json.readTree(http.get("/.well-known/oauth-authorization-server").body());

        assertEquals(json.readTree("""
                {"issuer": "http://localhost:8080",
                 "authorization_endpoint": "http://localhost:8080/oauth2/authorize",
                 "token_endpoint": "http://localhost:8080/oauth2/token",
                 "registration_endpoint": "http://localhost:8080/oauth2/register",
                 "jwks_uri": "http://localhost:8080/oauth2/jwks",
                 "scopes_supported": ["fitness"],
                 "response_types_supported": ["code"],
                 "grant_types_supported": ["authorization_code", "refresh_token"],
                 "token_endpoint_auth_methods_supported": ["none"],
                 "code_challenge_methods_supported": ["S256"]}"""), document);
    }

    @Test
    void thePublishedKeyIsOnlyThePublicHalf() throws Exception {
        JsonNode key = json.readTree(http.get("/oauth2/jwks").body()).get("keys").get(0);

        assertEquals(signingKey.getKeyID(), key.get("kid").asString());
        for (String privatePart : List.of("d", "p", "q", "dp", "dq", "qi")) {
            assertNull(key.get(privatePart), privatePart);
        }
    }

    @Test
    void thePasswordHashIsNotStoredWithTheSignIn() throws Exception {
        tokens(register("Claude", CLAUDE));

        String attributes = jdbc.queryForObject("SELECT attributes FROM oauth2_authorization", String.class);
        assertTrue(attributes.contains(USERNAME), "the sign-in is stored");
        assertFalse(attributes.contains("$2a$"), "but not the hash");
    }

    // ---------- helpers: what Claude does ----------

    private static String registration(String name, String redirectUri) {
        return """
                {"client_name": "%s", "redirect_uris": ["%s"], "grant_types": ["authorization_code", "refresh_token"],
                 "response_types": ["code"], "token_endpoint_auth_method": "none", "scope": "fitness"}"""
                .formatted(name, redirectUri);
    }

    private String register(String name, String redirectUri) throws Exception {
        HttpResponse<String> response = http.postJson("/oauth2/register", registration(name, redirectUri));
        assertEquals(201, response.statusCode(), response.body());
        return json.readTree(response.body()).get("client_id").asString();
    }

    private static String authorizeUrl(String clientId, String redirectUri, Map<String, String> changes) {
        Map<String, String> query = new HashMap<>(Map.of("response_type", "code", "client_id", clientId,
                "redirect_uri", redirectUri, "scope", "fitness", "state", "claude-state", "resource", RESOURCE,
                "code_challenge", CHALLENGE, "code_challenge_method", "S256"));
        query.putAll(changes);
        query.values().removeIf(String::isEmpty); // an empty change leaves the parameter out
        return "/oauth2/authorize?" + form(query);
    }

    private String authorizeError(String clientId, Map<String, String> changes) throws Exception {
        String location = location(http.get(authorizeUrl(clientId, CLAUDE, changes)));
        assertTrue(location.startsWith(CLAUDE + "?"), location);
        return query(location).get("error");
    }

    private static HttpResponse<String> swapCode(Http http, String clientId, String code, String redirectUri,
                                                 String verifier) throws Exception {
        return http.postForm("/oauth2/token", Map.of("grant_type", "authorization_code", "client_id", clientId,
                "code", code, "redirect_uri", redirectUri, "code_verifier", verifier, "resource", RESOURCE));
    }

    private static HttpResponse<String> refresh(Http http, String clientId, JsonNode tokens) throws Exception {
        return http.postForm("/oauth2/token", Map.of("grant_type", "refresh_token", "client_id", clientId,
                "refresh_token", tokens.get("refresh_token").asString(), "resource", RESOURCE));
    }

    // Everything up to and including the tokens.
    private JsonNode tokens(String clientId) throws Exception {
        String code = answer(http, signInUntilConsent(http, clientId, CLAUDE), true, CLAUDE).get("code");
        HttpResponse<String> response = swapCode(http, clientId, code, CLAUDE, VERIFIER);
        assertEquals(200, response.statusCode(), response.body());
        return json.readTree(response.body());
    }

    private void assertError(int status, String error, HttpResponse<String> response) {
        assertEquals(status, response.statusCode(), response.body());
        assertEquals(error, json.readTree(response.body()).get("error").asString());
    }

    // ---------- helpers: what I do in the browser ----------

    private static HttpResponse<String> logIn(Http http, String password) throws Exception {
        Matcher csrf = Pattern.compile("name=\"_csrf\"[^>]*value=\"([^\"]+)\"").matcher(http.get("/login").body());
        assertTrue(csrf.find(), "the sign-in form has a CSRF token");
        return http.postForm("/login", Map.of("username", USERNAME, "password", password, "_csrf", csrf.group(1)));
    }

    private HttpResponse<String> signInUntilConsent(Http http, String clientId, String redirectUri) throws Exception {
        http.get(authorizeUrl(clientId, redirectUri, Map.of()));
        HttpResponse<String> afterLogin = http.get(location(logIn(http, PASSWORD)));
        HttpResponse<String> consent = http.get(location(afterLogin));
        assertEquals(200, consent.statusCode(), consent.body());
        return consent;
    }

    // Presses Allow or Deny, and returns the parameters Claude gets in the redirect.
    private static Map<String, String> answer(Http http, HttpResponse<String> consent, boolean allow,
                                              String redirectUri) throws Exception {
        Map<String, String> fields = new HashMap<>();
        Matcher hidden = Pattern.compile("type=\"hidden\" name=\"([^\"]+)\" value=\"([^\"]+)\"").matcher(consent.body());
        while (hidden.find()) {
            fields.put(hidden.group(1), hidden.group(2));
        }
        assertEquals(2, fields.size());
        if (allow) {
            fields.put("scope", "fitness");
        }
        String location = location(http.postForm("/oauth2/authorize", fields));
        assertTrue(location.startsWith(redirectUri + "?"), location);
        return query(location);
    }

    // The same app again in the same browser: I'm signed in and said yes before, so it goes straight through.
    private String codeWithoutConsent(String clientId) throws Exception {
        return query(location(http.get(authorizeUrl(clientId, CLAUDE, Map.of())))).get("code");
    }

    // ---------- helpers: tokens I make myself ----------

    private static String forge(RSAKey key, String issuer, String audience, long secondsLeft) {
        Instant expires = Instant.now().plusSeconds(secondsLeft);
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer(issuer).audience(List.of(audience)).subject(USERNAME)
                .issuedAt(expires.minusSeconds(3600)).expiresAt(expires).build();
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)))
                .encode(JwtEncoderParameters.from(claims)).getTokenValue();
    }

    private static RSAKey strangersKey() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair pair = generator.generateKeyPair();
        return new RSAKey.Builder((RSAPublicKey) pair.getPublic()).privateKey(pair.getPrivate())
                .keyID(UUID.randomUUID().toString()).build();
    }

    // ---------- helpers: HTTP ----------

    // One browser: it keeps cookies and doesn't follow redirects, so the tests can look at each step.
    private static class Http {

        private final HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .followRedirects(HttpClient.Redirect.NEVER).connectTimeout(Duration.ofSeconds(5)).build();
        private final URI base;

        Http(int port) {
            this.base = URI.create("http://localhost:" + port);
        }

        HttpResponse<String> get(String address, String... headers) throws Exception {
            // What a real browser sends. With "application/json" in it, Spring would not remember the page to return to.
            HttpRequest.Builder request = request(address)
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8");
            if (headers.length > 0) {
                request.headers(headers);
            }
            return send(request.GET());
        }

        HttpResponse<String> postForm(String path, Map<String, String> fields) throws Exception {
            return send(request(path).header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(form(fields))));
        }

        HttpResponse<String> postJson(String path, String body) throws Exception {
            return send(request(path).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body)));
        }

        HttpResponse<String> mcp(String token) throws Exception {
            HttpRequest.Builder request = request("/mcp").header("Content-Type", "application/json")
                    .header("Accept", "application/json, text/event-stream")
                    .POST(HttpRequest.BodyPublishers.ofString(LIST_TOOLS));
            if (token != null) {
                request.header("Authorization", "Bearer " + token);
            }
            return send(request);
        }

        private HttpRequest.Builder request(String address) {
            return HttpRequest.newBuilder(base.resolve(address)).timeout(Duration.ofSeconds(10));
        }

        private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
            return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        }
    }

    private static String location(HttpResponse<String> response) {
        return response.headers().firstValue("Location")
                .orElseThrow(() -> new AssertionError("no redirect, but " + response.statusCode() + ": " + response.body()));
    }

    private static String form(Map<String, String> fields) {
        return fields.entrySet().stream()
                .map(field -> field.getKey() + "=" + URLEncoder.encode(field.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
    }

    private static Map<String, String> query(String address) {
        return UriComponentsBuilder.fromUriString(address).build().getQueryParams().toSingleValueMap();
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }

    private static String sha256(String text) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
