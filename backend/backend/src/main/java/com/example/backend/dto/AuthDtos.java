package com.example.backend.dto;

public class AuthDtos {

    public record RegisterRequest(
            String username,
            String email,
            String password
    ) {}

    public record LoginRequest(
            String email,
            String password
    ) {}

    public record AccountRequest(
            String username,
            String email
    ) {}

    public record PasswordRequest(
            String currentPassword,
            String newPassword
    ) {}

    public record UserResponse(
            Long id,
            String username,
            String email
    ) {}

    public record AuthResponse(
            String token,
            UserResponse user
    ) {}
}