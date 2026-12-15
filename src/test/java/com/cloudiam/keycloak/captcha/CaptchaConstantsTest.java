package com.cloudiam.keycloak.captcha;

import com.cloudiam.keycloak.captcha.altcha.AltchaCore;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CaptchaConstantsTest {

    @Test
    void messageKeyForShouldMapEachFailureCause() {
        assertThat(CaptchaConstants.messageKeyFor(AltchaCore.VerificationResult.MISSING))
                .isEqualTo(CaptchaConstants.MSG_RESPONSE_MISSING);
        assertThat(CaptchaConstants.messageKeyFor(AltchaCore.VerificationResult.INVALID))
                .isEqualTo(CaptchaConstants.MSG_VERIFICATION_FAILED);
    }

    @Test
    void messageKeyForShouldRejectSuccess() {
        assertThatThrownBy(() -> CaptchaConstants.messageKeyFor(AltchaCore.VerificationResult.OK))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
