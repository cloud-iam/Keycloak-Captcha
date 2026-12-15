package com.cloudiam.keycloak.captcha.altcha;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;

class AltchaCoreTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void answerShouldSolveTheChallenge() throws IOException, NoSuchAlgorithmException {
        AltchaCore.Challenge c = AltchaCore.issue(1_000);
        JsonNode json = MAPPER.readTree(c.json());
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest((json.get("salt").asText() + c.answer()).getBytes(StandardCharsets.UTF_8)));

        assertThat(json.get("challenge").asText()).isEqualTo(hash);
        assertThat(Integer.parseInt(c.answer())).isBetween(1, 1_000);
    }

    @Test
    void challengeShouldCarryWhatTheWidgetNeedsAndNotTheAnswer() throws IOException {
        AltchaCore.Challenge c = AltchaCore.issue(12_345);
        JsonNode json = MAPPER.readTree(c.json());

        assertThat(json.get("algorithm").asText()).isEqualTo("SHA-256");
        assertThat(json.get("maxnumber").asInt()).isEqualTo(12_345);
        assertThat(json.get("challenge").asText()).hasSize(64);
        assertThat(json.has("signature")).isTrue();
        assertThat(json.has("number")).isFalse();
    }

    @Test
    void rightNumberShouldPass() {
        assertThat(AltchaCore.check(payload("{\"number\":42}"), "42")).isEqualTo(AltchaCore.VerificationResult.OK);
    }

    @Test
    void wrongNumberShouldFail() {
        assertThat(AltchaCore.check(payload("{\"number\":43}"), "42")).isEqualTo(AltchaCore.VerificationResult.INVALID);
    }

    @Test
    void numberAsTextShouldFail() {
        assertThat(AltchaCore.check(payload("{\"number\":\"42\"}"), "42"))
                .isEqualTo(AltchaCore.VerificationResult.INVALID);
    }

    @Test
    void solutionShouldFailWhenNoChallengeIsPending() {
        assertThat(AltchaCore.check(payload("{\"number\":42}"), null))
                .isEqualTo(AltchaCore.VerificationResult.INVALID);
    }

    @Test
    void emptyPayloadShouldBeMissing() {
        assertThat(AltchaCore.check(null, "42")).isEqualTo(AltchaCore.VerificationResult.MISSING);
        assertThat(AltchaCore.check("", "42")).isEqualTo(AltchaCore.VerificationResult.MISSING);
    }

    @Test
    void garbagePayloadShouldFail() {
        assertThat(AltchaCore.check("not-base64!", "42")).isEqualTo(AltchaCore.VerificationResult.INVALID);
        assertThat(AltchaCore.check(payload("not json"), "42")).isEqualTo(AltchaCore.VerificationResult.INVALID);
        assertThat(AltchaCore.check(payload("{}"), "42")).isEqualTo(AltchaCore.VerificationResult.INVALID);
    }

    @Test
    void payloadThatIsNotAJsonObjectShouldFail() {
        for (String json : new String[] {"  \n ", "null", "[]", "42", "\"42\""}) {
            assertThat(AltchaCore.check(payload(json), "42")).as(json).isEqualTo(AltchaCore.VerificationResult.INVALID);
        }
    }

    @Test
    void isSuccessShouldBeTrueOnlyForOk() {
        assertThat(AltchaCore.VerificationResult.OK.isSuccess()).isTrue();
        assertThat(AltchaCore.VerificationResult.MISSING.isSuccess()).isFalse();
        assertThat(AltchaCore.VerificationResult.INVALID.isSuccess()).isFalse();
    }

    private static String payload(String json) {
        return Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }
}
