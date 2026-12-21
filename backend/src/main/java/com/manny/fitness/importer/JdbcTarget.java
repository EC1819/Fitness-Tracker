package com.manny.fitness.importer;

// Where a PostgreSQL JDBC URL points: host, port and database, and nothing else. A user name before @, a password and
// any ?query (like ?sslmode=require) are left out, so describe() is safe to print and is what confirm-target must equal.
// The error messages never repeat the URL, because a JDBC URL can hold a password.
public record JdbcTarget(String host, int port, String database) {

    private static final String PREFIX = "jdbc:postgresql://";
    private static final int DEFAULT_PORT = 5432;

    public static JdbcTarget parse(String url) {
        if (url == null || url.isBlank()) {
            throw new IllegalArgumentException("spring.datasource.url is not set. Set DB_URL.");
        }
        if (!url.regionMatches(true, 0, PREFIX, 0, PREFIX.length())) {
            throw new IllegalArgumentException("spring.datasource.url must start with " + PREFIX);
        }
        String rest = url.substring(PREFIX.length());
        int slash = rest.indexOf('/');
        int queryStart = firstIndexOf(rest, '?', '#');
        if (slash < 0 || (queryStart >= 0 && queryStart < slash)) {
            throw new IllegalArgumentException("spring.datasource.url must name a database, like "
                    + PREFIX + "host:5432/dbname");
        }
        String authority = rest.substring(0, slash);
        authority = authority.substring(authority.lastIndexOf('@') + 1); // anything before @ is a user, not a host
        if (authority.contains(",")) {
            throw new IllegalArgumentException("spring.datasource.url lists several hosts. The import needs exactly one.");
        }

        String path = rest.substring(slash + 1);
        int pathEnd = firstIndexOf(path, '?', '#');
        String database = pathEnd < 0 ? path : path.substring(0, pathEnd);
        if (database.isBlank() || database.contains("/")) {
            throw new IllegalArgumentException("spring.datasource.url must name a database, like "
                    + PREFIX + "host:5432/dbname");
        }

        String host;
        String portText;
        if (authority.startsWith("[")) { // an IPv6 address, like [::1]:5432
            int close = authority.indexOf(']');
            if (close < 0) {
                throw new IllegalArgumentException("spring.datasource.url has an IPv6 host without a closing ]");
            }
            host = authority.substring(0, close + 1);
            String after = authority.substring(close + 1);
            portText = after.startsWith(":") ? after.substring(1) : null;
        } else {
            int colon = authority.indexOf(':');
            host = colon < 0 ? authority : authority.substring(0, colon);
            portText = colon < 0 ? null : authority.substring(colon + 1);
        }
        if (host.isBlank()) {
            throw new IllegalArgumentException("spring.datasource.url has no host");
        }
        return new JdbcTarget(host, parsePort(portText), database);
    }

    // host:port/database, the form confirm-target uses.
    public String describe() {
        return host + ":" + port + "/" + database;
    }

    private static int parsePort(String text) {
        if (text == null || text.isEmpty()) {
            return DEFAULT_PORT;
        }
        try {
            int port = Integer.parseInt(text);
            if (port < 1 || port > 65535) {
                throw new NumberFormatException();
            }
            return port;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("spring.datasource.url has a port that isn't a number from 1 to 65535");
        }
    }

    private static int firstIndexOf(String text, char first, char second) {
        int a = text.indexOf(first);
        int b = text.indexOf(second);
        if (a < 0) {
            return b;
        }
        return b < 0 ? a : Math.min(a, b);
    }
}
