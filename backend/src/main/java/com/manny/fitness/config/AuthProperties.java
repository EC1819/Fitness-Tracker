package com.manny.fitness.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.auth")
public record AuthProperties(String username, String passwordHash, String jwtSecret, int tokenDays) {
}
