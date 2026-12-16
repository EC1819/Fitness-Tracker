package com.manny.fitness.controller;

import com.manny.fitness.config.AuthProperties;
import com.manny.fitness.dto.LoginRequest;
import com.manny.fitness.dto.LoginResponse;
import com.manny.fitness.service.TokenService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class AuthControllerTest {

    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final TokenService tokenService = mock(TokenService.class);
    private final AuthProperties authProperties = new AuthProperties("manny", "hashed-password", "secret", 7);
    private final AuthController controller = new AuthController(passwordEncoder, tokenService, authProperties);

    @Test
    void loginReturnsTokenWhenUsernameAndPasswordAreCorrect() {
        when(passwordEncoder.matches("correct-password", "hashed-password")).thenReturn(true);
        when(tokenService.generateToken("manny")).thenReturn("signed-token");

        ResponseEntity<LoginResponse> response = controller.login(new LoginRequest("manny", "correct-password"));

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("signed-token", response.getBody().token());
    }

    @Test
    void loginReturnsUnauthorizedWhenUsernameIsWrong() {
        ResponseEntity<LoginResponse> response = controller.login(new LoginRequest("not-manny", "correct-password"));

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        verifyNoInteractions(tokenService);
    }

    @Test
    void loginReturnsUnauthorizedWhenPasswordIsWrong() {
        when(passwordEncoder.matches("wrong-password", "hashed-password")).thenReturn(false);

        ResponseEntity<LoginResponse> response = controller.login(new LoginRequest("manny", "wrong-password"));

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        verifyNoInteractions(tokenService);
    }
}
