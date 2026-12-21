package com.manny.fitness;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;

// Starts the whole app once. Like every other database test it migrates its own throwaway schema and drops it
// afterwards, so running the tests never migrates a real database's public schema.
@SpringBootTest(properties = {
        "spring.flyway.default-schema=" + BackendApplicationTests.SCHEMA,
        "spring.jpa.properties.hibernate.default_schema=" + BackendApplicationTests.SCHEMA,
        "spring.datasource.hikari.connection-init-sql=SET search_path TO " + BackendApplicationTests.SCHEMA
})
@DirtiesContext
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class BackendApplicationTests {

    static final String SCHEMA = "backend_application_test";

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void contextLoads() {
    }

    @AfterAll
    void dropSchema() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
    }
}
