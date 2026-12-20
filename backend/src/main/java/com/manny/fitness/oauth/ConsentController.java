package com.manny.fitness.oauth;

import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.HtmlUtils;

import java.net.URI;

// The page after signing in that asks "let this app in?". Its form goes to POST /oauth2/authorize, which Spring handles.
@RestController
public class ConsentController {

    private static final OAuth2TokenType STATE = new OAuth2TokenType(OAuth2ParameterNames.STATE);

    private static final String PAGE = """
            <!DOCTYPE html>
            <html lang="en">
            <head>
              <meta charset="utf-8">
              <meta name="viewport" content="width=device-width, initial-scale=1">
              <title>Allow access? Fitness Tracker</title>
              <style>
                body { font-family: system-ui, sans-serif; max-width: 26rem; margin: 3rem auto; padding: 0 1rem; line-height: 1.5; }
                button { font: inherit; padding: 0.6rem 1.2rem; margin-right: 0.5rem; }
              </style>
            </head>
            <body>
              <h1>Allow access?</h1>
              <p><strong>%s</strong> wants to use your Fitness Tracker tools. It can read your plan, workouts, climbing
                and check-ins, save check-ins, and propose plan changes for you to approve.</p>
              <p>After you answer, you go to <strong>%s</strong>.</p>
              %s
              <form method="post" action="/oauth2/authorize">
                <input type="hidden" name="client_id" value="%s">
                <input type="hidden" name="state" value="%s">
                <button type="submit" name="scope" value="%s">Allow</button>
                <button type="submit">Deny</button>
              </form>
            </body>
            </html>
            """;

    private static final String LOOPBACK_WARNING = """
            <p>This is a program on this computer. Only allow it if you just started signing in yourself, for example
              from Claude Code.</p>""";

    private final OAuth2AuthorizationService authorizations;
    private final RegisteredClientRepository clients;

    public ConsentController(OAuth2AuthorizationService authorizations, RegisteredClientRepository clients) {
        this.authorizations = authorizations;
        this.clients = clients;
    }

    // "state" is a random text that Spring saved with this sign-in. It finds the sign-in again, and because nobody else
    // knows it, another website can't answer this page for me.
    @GetMapping(value = "/oauth2/consent", produces = "text/html;charset=UTF-8")
    public ResponseEntity<String> consentPage(@RequestParam String state) {
        OAuth2Authorization signIn = authorizations.findByToken(state, STATE);
        if (signIn == null) {
            return ResponseEntity.badRequest().body("This sign-in is no longer valid. Start again from Claude.");
        }
        RegisteredClient client = clients.findById(signIn.getRegisteredClientId());
        OAuth2AuthorizationRequest request = signIn.getAttribute(OAuth2AuthorizationRequest.class.getName());
        String redirectUri = request.getRedirectUri();

        // The app chose its own name, so it is escaped: a name with HTML in it is shown as text and never runs.
        return ResponseEntity.ok(PAGE.formatted(
                HtmlUtils.htmlEscape(client.getClientName()),
                HtmlUtils.htmlEscape(URI.create(redirectUri).getHost()),
                RedirectUris.isLoopback(redirectUri) ? LOOPBACK_WARNING : "",
                HtmlUtils.htmlEscape(client.getClientId()),
                HtmlUtils.htmlEscape(state),
                OAuthProperties.SCOPE));
    }
}
