package com.reservehub.booking.util;

import org.postgresql.util.PSQLException;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;

/** Unwraps a DataIntegrityViolationException to the PostgreSQL constraint name on a SQLSTATE 23505 violation. */
public final class ConstraintViolationInspector {

    private static final String UNIQUE_VIOLATION_SQLSTATE = "23505";

    private ConstraintViolationInspector() {
    }

    public static Optional<String> extractUniqueConstraint(DataIntegrityViolationException ex) {
        Throwable cause = ex;
        while (cause != null) {
            if (cause instanceof PSQLException psql
                    && UNIQUE_VIOLATION_SQLSTATE.equals(psql.getSQLState())
                    && psql.getServerErrorMessage() != null) {
                return Optional.ofNullable(psql.getServerErrorMessage().getConstraint());
            }
            cause = cause.getCause();
        }
        return Optional.empty();
    }
}
