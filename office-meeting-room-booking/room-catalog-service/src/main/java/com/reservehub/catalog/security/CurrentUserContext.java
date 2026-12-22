package com.reservehub.catalog.security;

/** Holds the trusted identity injected by api-gateway for the lifetime of the current request thread. */
public final class CurrentUserContext {

    private static final ThreadLocal<RequestPrincipal> HOLDER = new ThreadLocal<>();

    private CurrentUserContext() {
    }

    public static void set(RequestPrincipal principal) {
        HOLDER.set(principal);
    }

    public static RequestPrincipal get() {
        return HOLDER.get();
    }

    public static void clear() {
        HOLDER.remove();
    }
}
