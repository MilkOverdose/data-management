package com.example.backend.test;

import com.example.backend.dto.AuthDtos.*;
import com.example.backend.model.User;
import com.example.backend.repository.UserRepository;
import com.example.backend.security.JwtService;
import com.example.backend.security.LoginAttemptService;
import com.example.backend.service.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock UserRepository users;
    @Mock JwtService jwt;

    final PasswordEncoder encoder = new BCryptPasswordEncoder();
    AuthService service;

    @BeforeEach
    void setUp() {
        service = new AuthService(users, encoder, jwt, new LoginAttemptService());
    }

    private int statusOf(Runnable action) {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, action::run);
        return ex.getStatusCode().value();
    }

    @Test
    void registerCreatesUserAndReturnsToken() {
        when(users.existsByEmail("ana@mail.com")).thenReturn(false);
        when(users.save(any(User.class))).thenAnswer(i -> i.getArgument(0));
        when(jwt.generateToken(any(User.class))).thenReturn("token");

        AuthResponse res = service.register(new RegisterRequest("ana", "Ana@Mail.com", "password123"));

        assertEquals("token", res.token());
        assertEquals("ana@mail.com", res.user().email()); // email is lowercased
    }

    @Test
    void registerRejectsDuplicateEmail() {
        when(users.existsByEmail("ana@mail.com")).thenReturn(true);
        int status = statusOf(() ->
                service.register(new RegisterRequest("ana", "ana@mail.com", "password123")));
        assertEquals(409, status);
    }

    @Test
    void registerRejectsShortPassword() {
        int status = statusOf(() ->
                service.register(new RegisterRequest("ana", "ana@mail.com", "short")));
        assertEquals(400, status);
    }

    @Test
    void loginRejectsWrongPassword() {
        User user = new User("ana@mail.com", "ana", encoder.encode("password123"));
        when(users.findByEmail("ana@mail.com")).thenReturn(Optional.of(user));

        int status = statusOf(() -> service.login(new LoginRequest("ana@mail.com", "wrong-password")));
        assertEquals(401, status);
    }

    @Test
    void loginLocksOutAfterFiveFailures() {
        User user = new User("ana@mail.com", "ana", encoder.encode("password123"));
        when(users.findByEmail("ana@mail.com")).thenReturn(Optional.of(user));

        for (int i = 0; i < 5; i++) {
            assertEquals(401, statusOf(() -> service.login(new LoginRequest("ana@mail.com", "bad"))));
        }
        // even the correct password is refused while locked
        assertEquals(429, statusOf(() -> service.login(new LoginRequest("ana@mail.com", "password123"))));
    }

    @Test
    void changePasswordRejectsWrongCurrentPassword() {
        User user = new User("ana@mail.com", "ana", encoder.encode("password123"));
        int status = statusOf(() ->
                service.changePassword(user, new PasswordRequest("nope", "newpassword123")));
        assertEquals(400, status);
    }
}