package com.reservehub.booking.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

/** Computes the canonical SHA-256 request hash used to detect idempotency-key payload mismatches. */
public final class RequestHashUtil {

    private RequestHashUtil() {
    }

    public static String canonicalHash(UUID roomId, UUID slotId, String organizerEmail, String meetingTitle) {
        String normalizedTitle = meetingTitle == null ? "" : meetingTitle.trim();
        String canonical = String.join("|",
                roomId.toString(),
                slotId.toString(),
                organizerEmail.toLowerCase(),
                normalizedTitle);

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
