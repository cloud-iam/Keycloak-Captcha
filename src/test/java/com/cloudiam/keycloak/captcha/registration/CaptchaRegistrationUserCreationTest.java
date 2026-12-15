package com.cloudiam.keycloak.captcha.registration;

import com.cloudiam.keycloak.captcha.CaptchaConstants;
import org.junit.jupiter.api.Test;
import org.keycloak.provider.ProviderConfigProperty;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CaptchaRegistrationUserCreationTest {

    private final CaptchaRegistrationUserCreation factory = new CaptchaRegistrationUserCreation();

    @Test
    void shouldExposeStableProviderId() {
        assertThat(factory.getId()).isEqualTo("ciam-captcha-reg-user-creation");
    }

    @Test
    void shouldBeConfigurable() {
        assertThat(factory.isConfigurable()).isTrue();
    }

    @Test
    void shouldExposeAltchaTuningConfigProperties() {
        List<ProviderConfigProperty> properties = factory.getConfigProperties();
        assertThat(properties).extracting(ProviderConfigProperty::getName)
                .containsExactly(CaptchaConstants.MAX_NUMBER);
    }

    @Test
    void shouldNotRequireExistingUser() {
        assertThat(factory.requiresUser()).isFalse();
    }
}
