package com.manny.fitness.oauth;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RedirectUrisTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "https://claude.ai/api/mcp/auth_callback",
            "http://localhost:3118/callback",
            "http://localhost/callback",
            "http://127.0.0.1:52100/callback"
    })
    void claudeAndLoopbackAddressesAreAllowed(String uri) {
        assertTrue(RedirectUris.isAllowed(uri));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
            "",
            "https://evil.example/callback",
            "http://claude.ai/api/mcp/auth_callback",           // not HTTPS
            "https://claude.ai/api/mcp/auth_callback/",         // almost the same is not the same
            "https://claude.ai/api/mcp/auth_callback?next=x",
            "https://claude.ai.evil.example/api/mcp/auth_callback",
            "http://localhost.evil.example/callback",
            "http://localhost:3118@evil.example/callback",      // the host is evil.example, localhost is a username
            "http://localhost:3118/other",
            "http://localhost:3118/callback?next=x",
            "http://localhost:3118/callback#x",
            "https://localhost:3118/callback",
            "http://192.168.1.5:3118/callback",
            "http://localhost:3118/callback\nhttps://evil.example"
    })
    void everythingElseIsRefused(String uri) {
        assertFalse(RedirectUris.isAllowed(uri));
        assertFalse(RedirectUris.isRegistered(uri, List.of(RedirectUris.CLAUDE, "http://localhost:3118/callback")));
    }

    @Test
    void aLoopbackAddressMatchesOnAnyPortButKeepsItsHost() {
        List<String> registered = List.of("http://localhost:3118/callback");

        assertTrue(RedirectUris.isRegistered("http://localhost:3118/callback", registered));
        assertTrue(RedirectUris.isRegistered("http://localhost:4000/callback", registered));
        assertFalse(RedirectUris.isRegistered("http://127.0.0.1:3118/callback", registered));
    }

    @Test
    void anAllowedAddressStillHasToBeRegisteredByThisClient() {
        assertFalse(RedirectUris.isRegistered(RedirectUris.CLAUDE, List.of("http://localhost:3118/callback")));
    }
}
