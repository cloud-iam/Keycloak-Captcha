package com.cloudiam.keycloak.captcha.reset;

import com.cloudiam.keycloak.captcha.Captcha;
import com.cloudiam.keycloak.captcha.CaptchaConfigProperties;
import com.cloudiam.keycloak.captcha.CaptchaConstants;
import com.cloudiam.keycloak.captcha.altcha.AltchaCore;
import com.cloudiam.keycloak.captcha.altcha.AltchaWidgetInjector;
import jakarta.ws.rs.core.Response;
import org.jboss.logging.Logger;
import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.authentication.authenticators.resetcred.ResetCredentialChooseUser;
import org.keycloak.provider.ProviderConfigProperty;

import java.util.List;

public class CaptchaResetCredentialChooseUser extends ResetCredentialChooseUser {

    private static final Logger LOGGER = Logger.getLogger(CaptchaResetCredentialChooseUser.class);

    public static final String PROVIDER_ID = "ciam-captcha-reset-credentials";

    static final String RESET_FORM_ID = "kc-reset-password-form";

    @Override
    public String getId() {
        return PROVIDER_ID;
    }

    @Override
    public String getDisplayType() {
        return "CAPTCHA Choose User";
    }

    @Override
    public String getHelpText() {
        return "Replaces Choose User in the reset credentials flow: also checks an invisible "
                + "ALTCHA proof-of-work, on the same submit.";
    }

    @Override
    public boolean isConfigurable() {
        return true;
    }

    @Override
    public List<ProviderConfigProperty> getConfigProperties() {
        return CaptchaConfigProperties.list();
    }

    @Override
    public void authenticate(AuthenticationFlowContext context) {
        addChallenge(context);
        super.authenticate(context);
    }

    @Override
    public void action(AuthenticationFlowContext context) {
        AltchaCore.VerificationResult result = Captcha.verify(context.getSession(), context.getAuthenticationSession(),
                context.getHttpRequest().getDecodedFormParameters());
        addChallenge(context);

        if (!result.isSuccess()) {
            context.getEvent().error(CaptchaConstants.EVENT_ERROR);
            LOGGER.debugf("ALTCHA verification failed (surface=reset, realm=%s, cause=%s)",
                    context.getRealm().getName(), result);
            Response challenge = context.form()
                    .setExecution(context.getExecution().getId())
                    .setError(CaptchaConstants.messageKeyFor(result))
                    .createPasswordReset();
            context.challenge(challenge);
            return;
        }

        LOGGER.debugf("ALTCHA verification ok (surface=reset, realm=%s)", context.getRealm().getName());
        super.action(context);
    }

    private static void addChallenge(AuthenticationFlowContext context) {
        AltchaWidgetInjector.inject(context.form(), context.getSession(), context.getAuthenticationSession(),
                context.getAuthenticatorConfig(), RESET_FORM_ID);
    }
}
