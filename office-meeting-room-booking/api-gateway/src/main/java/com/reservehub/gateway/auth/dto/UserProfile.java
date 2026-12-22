package com.reservehub.gateway.auth.dto;

public record UserProfile(
        String email,
        String name,
        String role
) {
}
