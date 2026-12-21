package com.manny.fitness;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.SpringApplication;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The test-only guard that keeps every Spring test on a local database. No database is used here.
class LocalDatabaseGuardTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "jdbc:postgresql://localhost:5432/fitness",
            "jdbc:postgresql://127.0.0.1:55432/fitness_test",
            "jdbc:postgresql://localhost/fitness",
            "jdbc:postgresql://LOCALHOST:5432/fitness?sslmode=disable",
            "jdbc:postgresql://localhost:5432,127.0.0.1:5433/fitness"})
    void localHostsPass(String url) {
        assertDoesNotThrow(() -> LocalDatabaseGuard.check(url));
    }

    @Test
    void aRemoteHostIsRefusedAndOnlyTheHostIsShown() {
        String url = "jdbc:postgresql://ep-quiet-sky-123456.us-east-2.aws.neon.tech/neondb?user=someone"
                + "&password=made-up-password&sslmode=require";

        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> LocalDatabaseGuard.check(url));

        assertTrue(ex.getMessage().contains("'ep-quiet-sky-123456.us-east-2.aws.neon.tech'"), ex.getMessage());
        assertFalse(ex.getMessage().contains("made-up-password"));
        assertFalse(ex.getMessage().contains("someone"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "jdbc:postgresql://localhost:5432,db.example.com:5432/fitness",
            "jdbc:postgresql://db.example.com/fitness",
            "jdbc:postgresql://10.0.0.5:5432/fitness",
            "jdbc:postgresql://[::1]:5432/fitness",
            "jdbc:postgresql://localhost.example.com/fitness",
            "jdbc:postgresql://user@db.example.com/fitness",
            "jdbc:postgresql:///fitness"})
    void anyHostThatIsNotLocalhostOr127001IsRefused(String url) {
        assertThrows(IllegalStateException.class, () -> LocalDatabaseGuard.check(url));
    }

    @Test
    void theHostsAreReadWithoutPortsOrUsers() {
        assertEquals(List.of("localhost", "db.example.com"),
                LocalDatabaseGuard.hosts("jdbc:postgresql://localhost:5432,db.example.com:6543/fitness?x=1"));
        assertEquals(List.of("db.example.com"), LocalDatabaseGuard.hosts("jdbc:postgresql://me@db.example.com/x"));
    }

    @Test
    void aMissingOrNonPostgresUrlIsRefused() {
        assertThrows(IllegalStateException.class, () -> LocalDatabaseGuard.check(null));
        assertThrows(IllegalStateException.class, () -> LocalDatabaseGuard.check(" "));
        assertThrows(IllegalStateException.class, () -> LocalDatabaseGuard.check("jdbc:h2:mem:test"));
        assertThrows(IllegalStateException.class, () -> LocalDatabaseGuard.check("jdbc:postgresql:fitness"));
    }

    // The whole app, started the way a Spring test starts it, with a remote database. The guard runs from the test
    // spring.factories and stops it while the settings are read: the error is the guard's, not a failed connection.
    @Test
    void aSpringTestWithARemoteDatabaseFailsBeforeAnyConnection() {
        SpringApplication app = new SpringApplication(BackendApplication.class);

        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> app.run(
                "--spring.datasource.url=jdbc:postgresql://db.example.com:5432/fitness"));

        assertTrue(ex.getMessage().startsWith("Tests only run against a local PostgreSQL"), ex.getMessage());
        assertTrue(ex.getMessage().contains("'db.example.com'"));
    }
}
