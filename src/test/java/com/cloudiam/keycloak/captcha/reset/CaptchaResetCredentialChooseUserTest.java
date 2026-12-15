package com.cloudiam.keycloak.captcha.reset;

import com.cloudiam.keycloak.captcha.CaptchaConstants;
import org.junit.jupiter.api.Test;
import org.keycloak.provider.ProviderConfigProperty;

import static org.assertj.core.api.Assertions.assertThat;

class CaptchaResetCredentialChooseUserTest {

    private final CaptchaResetCredentialChooseUser factory = new CaptchaResetCredentialChooseUser();

    @Test
    void shouldExposeStableProviderId() {
        assertThat(factory.getId()).isEqualTo("ciam-captcha-reset-credentials");
    }

    @Test
    void shouldBeConfigurable() {
        assertThat(factory.isConfigurable()).isTrue();
    }

    @Test
    void shouldExposeMaxNumberOnly() {
        assertThat(factory.getConfigProperties()).extracting(ProviderConfigProperty::getName)
                .containsExactly(CaptchaConstants.MAX_NUMBER);
    }
}
