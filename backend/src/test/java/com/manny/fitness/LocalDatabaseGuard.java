package com.manny.fitness;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

// TEST CODE ONLY. Stops every Spring test before it can touch a database that isn't on this computer.
//
// An EnvironmentPostProcessor runs while Spring Boot is still reading the settings, before any bean (and so before the
// DataSource, Flyway or Hibernate) exists. It is registered in src/test/resources/META-INF/spring.factories, which is
// only on the test classpath, so the real app never runs it. LOWEST_PRECEDENCE makes it run after application.yaml and
// the test's own properties are loaded, so it checks the URL the test would really use.
//
// The error names only the host, never the whole URL, because a JDBC URL can hold a user name and password.
public class LocalDatabaseGuard implements EnvironmentPostProcessor, Ordered {

    private static final String PREFIX = "jdbc:postgresql://";
    private static final Set<String> LOCAL_HOSTS = Set.of("localhost", "127.0.0.1");

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        check(environment.getProperty("spring.datasource.url"));
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }

    // Every host in the URL must be local. PostgreSQL URLs can list several, like host1:5432,host2:5432.
    static void check(String url) {
        for (String host : hosts(url)) {
            if (!LOCAL_HOSTS.contains(host)) {
                throw new IllegalStateException("Tests only run against a local PostgreSQL (localhost or 127.0.0.1), "
                        + "but spring.datasource.url points at host '" + host + "'. Point DB_URL at a local test "
                        + "database.");
            }
        }
    }

    static List<String> hosts(String url) {
        if (url == null || url.isBlank()) {
            throw new IllegalStateException("Tests need spring.datasource.url to point at a local PostgreSQL, "
                    + "but it isn't set.");
        }
        if (!url.regionMatches(true, 0, PREFIX, 0, PREFIX.length())) {
            throw new IllegalStateException("Tests need spring.datasource.url to start with " + PREFIX
                    + "localhost or " + PREFIX + "127.0.0.1.");
        }
        String rest = url.substring(PREFIX.length());
        int end = rest.length();
        for (char stop : new char[]{'/', '?', '#'}) {
            int index = rest.indexOf(stop);
            if (index >= 0 && index < end) {
                end = index;
            }
        }
        String authority = rest.substring(0, end);
        authority = authority.substring(authority.lastIndexOf('@') + 1); // anything before @ is a user, not a host

        List<String> hosts = new ArrayList<>();
        for (String hostAndPort : authority.split(",", -1)) {
            hosts.add(hostOnly(hostAndPort).toLowerCase(Locale.ROOT));
        }
        return hosts;
    }

    // "[::1]:5432" keeps "[::1]" (which isn't allowed), "localhost:5432" gives "localhost", "" stays "" (not allowed).
    private static String hostOnly(String hostAndPort) {
        String value = hostAndPort.strip();
        if (value.startsWith("[")) {
            int close = value.indexOf(']');
            return close < 0 ? value : value.substring(0, close + 1);
        }
        int colon = value.indexOf(':');
        return colon < 0 ? value : value.substring(0, colon);
    }
}
