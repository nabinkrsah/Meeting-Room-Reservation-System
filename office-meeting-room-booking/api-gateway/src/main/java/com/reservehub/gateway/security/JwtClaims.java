package com.reservehub.gateway.security;

public record JwtClaims(
        String email,
        String name,
        String role
) {
}
