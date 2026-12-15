package com.cloudiam.keycloak.captcha;

import org.keycloak.models.AuthenticatorConfigModel;

public final class CaptchaConfigResolver {

    private CaptchaConfigResolver() {
    }

    /** The configured difficulty, or the default when unset, not a number, or below 1. */
    public static int resolveMaxNumber(AuthenticatorConfigModel config) {
        String raw = config == null ? null : config.getConfig().get(CaptchaConstants.MAX_NUMBER);
        if (raw == null || raw.isEmpty()) {
            return CaptchaConstants.DEFAULT_MAX_NUMBER;
        }
        try {
            int value = Integer.parseInt(raw);
            return value >= 1 ? value : CaptchaConstants.DEFAULT_MAX_NUMBER;
        } catch (NumberFormatException e) {
            return CaptchaConstants.DEFAULT_MAX_NUMBER;
        }
    }
}
