package com.example.backend.controller;

import com.example.backend.dto.AuthDtos.*;
import com.example.backend.model.User;
import com.example.backend.service.AuthService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/register")
    public AuthResponse register(@RequestBody RegisterRequest req) {
        return auth.register(req);
    }

    @PostMapping("/login")
    public AuthResponse login(@RequestBody LoginRequest req) {
        return auth.login(req);
    }

    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal User user) {
        return auth.toResponse(user);
    }

    @PutMapping("/account")
    public UserResponse updateAccount(@AuthenticationPrincipal User user,
                                      @RequestBody AccountRequest req) {
        return auth.updateAccount(user, req);
    }

    @PutMapping("/password")
    public ResponseEntity<Void> changePassword(@AuthenticationPrincipal User user,
                                               @RequestBody PasswordRequest req) {
        auth.changePassword(user, req);
        return ResponseEntity.noContent().build();
    }
}