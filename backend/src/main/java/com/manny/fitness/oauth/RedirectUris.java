package com.manny.fitness.oauth;

import java.util.Collection;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Where the server may send the browser after I sign in. The one-time code travels in that address, so an address that
// isn't Claude's would hand the code to a stranger.
final class RedirectUris {

    static final String CLAUDE = "https://claude.ai/api/mcp/auth_callback";

    // Claude Code listens on my own computer (a "loopback" address), on a port it picks each time.
    private static final Pattern LOOPBACK = Pattern.compile("http://(localhost|127\\.0\\.0\\.1)(:\\d{1,5})?/callback");

    private RedirectUris() {
    }

    static boolean isAllowed(String uri) {
        return uri != null && (uri.equals(CLAUDE) || isLoopback(uri));
    }

    static boolean isLoopback(String uri) {
        return LOOPBACK.matcher(uri).matches();
    }

    // Has the client registered this address? For a loopback address the port may differ, because Claude Code can pick
    // another one the next time it signs in (RFC 8252, section 7.3).
    static boolean isRegistered(String uri, Collection<String> registered) {
        return isAllowed(uri) && registered.stream().anyMatch(known -> withoutPort(known).equals(withoutPort(uri)));
    }

    private static String withoutPort(String uri) {
        Matcher loopback = LOOPBACK.matcher(uri);
        return loopback.matches() ? "http://" + loopback.group(1) + "/callback" : uri;
    }
}
