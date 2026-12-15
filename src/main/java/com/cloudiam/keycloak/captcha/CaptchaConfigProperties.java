package com.cloudiam.keycloak.captcha;

import org.keycloak.provider.ProviderConfigProperty;

import java.util.List;

public final class CaptchaConfigProperties {

    private CaptchaConfigProperties() {
    }

    public static List<ProviderConfigProperty> list() {
        return List.of(new ProviderConfigProperty(
                CaptchaConstants.MAX_NUMBER,
                "PoW max number",
                "Upper bound of the proof-of-work search space. Higher = slower for bots, slightly slower for users.",
                ProviderConfigProperty.STRING_TYPE,
                Integer.toString(CaptchaConstants.DEFAULT_MAX_NUMBER)));
    }
}
