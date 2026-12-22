package com.reservehub.catalog.security;

public record RequestPrincipal(String email, String name, String role) {

    public boolean isAdmin() {
        return "OFFICE_ADMIN".equalsIgnoreCase(role);
    }
}
