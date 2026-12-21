package com.manny.fitness.importer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class JdbcTargetTest {

    // The made-up host is not a real database.
    @ParameterizedTest
    @CsvSource({
            "jdbc:postgresql://localhost:5432/fitness, localhost:5432/fitness",
            "jdbc:postgresql://localhost/fitness, localhost:5432/fitness",
            "jdbc:postgresql://127.0.0.1:55433/import_check, 127.0.0.1:55433/import_check",
            "jdbc:postgresql://ep-example-123456.us-east-2.aws.example.tech/neondb?sslmode=require, "
                    + "ep-example-123456.us-east-2.aws.example.tech:5432/neondb",
            "JDBC:POSTGRESQL://db.example.com:6543/app#fragment, db.example.com:6543/app",
            "jdbc:postgresql://[::1]:5433/fitness, [::1]:5433/fitness"
    })
    void describesHostPortAndDatabase(String url, String expected) {
        assertEquals(expected, JdbcTarget.parse(url).describe());
    }

    // A user and password in the URL are never part of the target, and no error repeats the URL.
    @Test
    void leavesOutTheUserAndPassword() {
        JdbcTarget target = JdbcTarget.parse("jdbc:postgresql://someone:not-a-real-password@db.example.com:5432/app"
                + "?user=someone&password=not-a-real-password");

        assertEquals("db.example.com:5432/app", target.describe());
        assertFalse(target.toString().contains("password"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "jdbc:mysql://localhost:3306/fitness",
            "jdbc:postgresql://localhost:5432",
            "jdbc:postgresql://localhost:5432/",
            "jdbc:postgresql://localhost:5432?password=not-a-real-password",
            "jdbc:postgresql://host1:5432,host2:5432/fitness",
            "jdbc:postgresql://localhost:notaport/fitness",
            "jdbc:postgresql://localhost:70000/fitness",
            "jdbc:postgresql://:5432/fitness",
            "jdbc:postgresql://[::1:5432/fitness"
    })
    void refusesUrlsWithoutExactlyOneHostAndADatabase(String url) {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> JdbcTarget.parse(url));

        assertFalse(ex.getMessage().contains("not-a-real-password"));
    }

    @Test
    void refusesAMissingUrl() {
        assertThrows(IllegalArgumentException.class, () -> JdbcTarget.parse(null));
    }
}
