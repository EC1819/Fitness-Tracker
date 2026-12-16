package com.manny.fitness.controller;

import com.manny.fitness.config.AuthProperties;
import com.manny.fitness.dto.LoginRequest;
import com.manny.fitness.dto.LoginResponse;
import com.manny.fitness.service.TokenService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final AuthProperties authProperties;

    public AuthController(PasswordEncoder passwordEncoder, TokenService tokenService, AuthProperties authProperties) {
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.authProperties = authProperties;
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        boolean ok = request.username().equals(authProperties.username())
                && passwordEncoder.matches(request.password(), authProperties.passwordHash());

        if (!ok) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        return ResponseEntity.ok(new LoginResponse(tokenService.generateToken(authProperties.username())));
    }
}
