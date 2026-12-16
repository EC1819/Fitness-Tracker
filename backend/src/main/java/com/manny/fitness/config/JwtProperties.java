package com.manny.fitness.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties("app.auth")
public record JwtProperties(String username, String passwordHash, String jwtSecret, int tokenDays) {
}
