package com.reservehub.booking.util;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;

/** Generates readable booking references in the format BK-YYYYMMDD-XXXXX. */
public final class BookingReferenceGenerator {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final SecureRandom RANDOM = new SecureRandom();

    private BookingReferenceGenerator() {
    }

    public static String generate() {
        byte[] bytes = new byte[3];
        RANDOM.nextBytes(bytes);
        String hex = HexFormat.of().withUpperCase().formatHex(bytes).substring(0, 5);
        return "BK-" + LocalDate.now().format(DATE_FORMAT) + "-" + hex;
    }
}
