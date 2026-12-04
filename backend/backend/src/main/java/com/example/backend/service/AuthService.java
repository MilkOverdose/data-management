package com.example.backend.service;

import com.example.backend.dto.AuthDtos.*;
import com.example.backend.model.User;
import com.example.backend.repository.UserRepository;
import com.example.backend.security.JwtService;
import com.example.backend.security.LoginAttemptService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final LoginAttemptService attempts;

    public AuthService(UserRepository users, PasswordEncoder encoder,
                       JwtService jwt, LoginAttemptService attempts) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
        this.attempts = attempts;
    }

    public AuthResponse register(RegisterRequest req) {
        String email = normalizeEmail(req.email());
        String username = clean(req.username());
        validateEmail(email);
        if (username.isEmpty()) throw bad("Username is required");
        validatePassword(req.password());

        if (users.existsByEmail(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already registered");
        }

        User saved = users.save(new User(email, username, encoder.encode(req.password())));
        return new AuthResponse(jwt.generateToken(saved), toResponse(saved));
    }

    public AuthResponse login(LoginRequest req) {
        String email = normalizeEmail(req.email());
        attempts.checkAllowed(email);

        User user = users.findByEmail(email)
                .filter(u -> req.password() != null && encoder.matches(req.password(), u.getPassword()))
                .orElse(null);

        if (user == null) {
            attempts.recordFailure(email);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }

        attempts.reset(email);
        return new AuthResponse(jwt.generateToken(user), toResponse(user));
    }

    public UserResponse updateAccount(User current, AccountRequest req) {
        String email = normalizeEmail(req.email());
        String username = clean(req.username());
        validateEmail(email);
        if (username.isEmpty()) throw bad("Username is required");

        if (!email.equals(current.getEmail()) && users.existsByEmail(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already in use");
        }

        current.setEmail(email);
        current.setUsername(username);
        return toResponse(users.save(current));
    }

    public void changePassword(User current, PasswordRequest req) {
        if (req.currentPassword() == null
                || !encoder.matches(req.currentPassword(), current.getPassword())) {
            throw bad("Current password is incorrect");
        }
        validatePassword(req.newPassword());
        current.setPassword(encoder.encode(req.newPassword()));
        users.save(current);
    }

    public UserResponse toResponse(User u) {
        return new UserResponse(u.getId(), u.getUsername(), u.getEmail());
    }

    // ---------- helpers ----------
    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase();
    }

    private String clean(String s) {
        return s == null ? "" : s.trim();
    }

    private void validateEmail(String email) {
        if (!email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) throw bad("Invalid email");
    }

    private void validatePassword(String password) {
        if (password == null || password.length() < 8) {
            throw bad("Password must be at least 8 characters");
        }
    }

    private ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}