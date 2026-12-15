package com.cloudiam.keycloak.captcha.login;

import com.cloudiam.keycloak.captcha.CaptchaConstants;
import org.junit.jupiter.api.Test;
import org.keycloak.models.AuthenticationExecutionModel;
import org.keycloak.provider.ProviderConfigProperty;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CaptchaUsernamePasswordFormFactoryTest {

    private final CaptchaUsernamePasswordFormFactory factory = new CaptchaUsernamePasswordFormFactory();

    @Test
    void shouldExposeStableProviderId() {
        assertThat(factory.getId()).isEqualTo("ciam-captcha-username-password");
    }

    @Test
    void shouldBeConfigurable() {
        assertThat(factory.isConfigurable()).isTrue();
    }

    @Test
    void shouldOnlyAllowRequired() {
        assertThat(factory.getRequirementChoices())
                .containsExactly(AuthenticationExecutionModel.Requirement.REQUIRED);
    }

    @Test
    void shouldNotAllowUserSetup() {
        assertThat(factory.isUserSetupAllowed()).isFalse();
    }

    @Test
    void shouldExposeAltchaTuningConfigProperties() {
        List<ProviderConfigProperty> properties = factory.getConfigProperties();
        assertThat(properties).extracting(ProviderConfigProperty::getName)
                .containsExactly(CaptchaConstants.MAX_NUMBER);
    }
}
