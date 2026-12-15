package com.cloudiam.keycloak.captcha.altcha;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;

/**
 * ALTCHA proof-of-work: the browser is given {@code sha256(salt + number)} and must find {@code number}.
 * The answer stays on the server (see {@code Captcha}), so challenges are neither signed nor dated.
 */
public final class AltchaCore {

    private static final SecureRandom RAND = new SecureRandom();
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private AltchaCore() {
    }

    /** A challenge as the widget expects it, its unique id (the random salt), and the answer to keep on the server. */
    public record Challenge(String json, String id, String answer) {
    }

    /** Outcome of checking a solution: anything but {@link #OK} is a rejection. */
    public enum VerificationResult {
        /** The submitted number is the answer. */
        OK,
        /** Nothing was submitted. */
        MISSING,
        /** Malformed, wrong, or no challenge pending. */
        INVALID;

        public boolean isSuccess() {
            return this == OK;
        }
    }

    public static Challenge issue(int maxnumber) {
        byte[] saltBytes = new byte[12];
        RAND.nextBytes(saltBytes);
        String salt = HexFormat.of().formatHex(saltBytes);
        int number = RAND.nextInt(maxnumber) + 1;
        try {
            // The widget requires a signature field; nothing is signed since the answer never leaves the server.
            String json = MAPPER.writeValueAsString(Map.of(
                    "algorithm", "SHA-256",
                    "challenge", sha256Hex(salt + number),
                    "maxnumber", maxnumber,
                    "salt", salt,
                    "signature", ""));
            return new Challenge(json, salt, Integer.toString(number));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize ALTCHA challenge", e);
        }
    }

    /** Checks the widget's payload (base64 JSON) against the expected answer, failing closed. */
    public static VerificationResult check(String payloadB64, String expectedAnswer) {
        if (payloadB64 == null || payloadB64.isEmpty()) {
            return VerificationResult.MISSING;
        }
        if (expectedAnswer == null) {
            return VerificationResult.INVALID;
        }
        JsonNode payload;
        try {
            payload = MAPPER.readTree(Base64.getDecoder().decode(payloadB64));
        } catch (IllegalArgumentException | IOException e) {
            return VerificationResult.INVALID;
        }
        if (payload == null) {
            return VerificationResult.INVALID;
        }
        JsonNode number = payload.get("number");
        if (number == null || !number.isIntegralNumber()) {
            return VerificationResult.INVALID;
        }
        if (!number.asText().equals(expectedAnswer)) {
            return VerificationResult.INVALID;
        }
        return VerificationResult.OK;
    }

    private static String sha256Hex(String data) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(data.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
