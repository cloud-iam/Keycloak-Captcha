package com.cloudiam.keycloak.captcha;

import com.cloudiam.keycloak.captcha.altcha.AltchaCore;

public final class CaptchaConstants {

    private CaptchaConstants() {
    }

    public static final String MAX_NUMBER = "max.number";

    /**
     * Upper bound of the proof-of-work search space (average work ≈ {@code maxnumber / 2}
     * SHA-256 hashes). This is the main hardening lever against a JS-capable headless
     * attacker: raising it multiplies the per-attempt cost linearly. It is deliberately
     * kept at 50&nbsp;000 by default rather than higher, because the PoW runs on the
     * client and a larger value burdens low-power and assistive-technology devices —
     * an accessibility concern. Tune upward per realm
     * (e.g. 500&nbsp;000) only when bot pressure justifies the extra client CPU.
     */
    public static final int DEFAULT_MAX_NUMBER = 50_000;

    public static final String FORM_FIELD_ALTCHA_RESPONSE = "altcha";

    /** Error recorded in Keycloak's login, reset and registration events when the proof-of-work fails. */
    public static final String EVENT_ERROR = "captcha_failed";

    /** i18n key shown when no ALTCHA solution was submitted. */
    public static final String MSG_RESPONSE_MISSING = "captchaResponseMissing";
    /** i18n key shown when an ALTCHA solution was submitted but rejected. */
    public static final String MSG_VERIFICATION_FAILED = "captchaVerificationFailed";

    /**
     * Maps a failed verification to the localized form-message key, shared by all three
     * surfaces (login / reset / registration) so the mapping has a single source of truth.
     * The {@code switch} has no silent fallthrough: a new {@link AltchaCore.VerificationResult}
     * forces an explicit decision here rather than defaulting on each surface.
     *
     * @throws IllegalArgumentException if called for {@link AltchaCore.VerificationResult#OK}
     *                                  (success has no error message).
     */
    public static String messageKeyFor(AltchaCore.VerificationResult result) {
        switch (result) {
            case MISSING:
                return MSG_RESPONSE_MISSING;
            case INVALID:
                return MSG_VERIFICATION_FAILED;
            case OK:
            default:
                throw new IllegalArgumentException("No CAPTCHA error message for result: " + result);
        }
    }
}
