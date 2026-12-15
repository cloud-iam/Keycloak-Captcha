package com.cloudiam.keycloak.captcha.login;

import com.cloudiam.keycloak.captcha.Captcha;
import com.cloudiam.keycloak.captcha.CaptchaConstants;
import com.cloudiam.keycloak.captcha.altcha.AltchaCore;
import com.cloudiam.keycloak.captcha.altcha.AltchaWidgetInjector;
import jakarta.ws.rs.core.Response;
import org.jboss.logging.Logger;
import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.authentication.authenticators.browser.UsernamePasswordForm;
import org.keycloak.models.KeycloakSession;

public class CaptchaUsernamePasswordForm extends UsernamePasswordForm {

    private static final Logger LOGGER = Logger.getLogger(CaptchaUsernamePasswordForm.class);

    static final String LOGIN_FORM_ID = "kc-form-login";

    public CaptchaUsernamePasswordForm(KeycloakSession session) {
        super(session);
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
            LOGGER.debugf("ALTCHA verification failed (surface=login, realm=%s, cause=%s)",
                    context.getRealm().getName(), result);
            Response challenge = context.form()
                    .setExecution(context.getExecution().getId())
                    .setError(CaptchaConstants.messageKeyFor(result))
                    .createLoginUsernamePassword();
            context.challenge(challenge);
            return;
        }

        LOGGER.debugf("ALTCHA verification ok (surface=login, realm=%s)", context.getRealm().getName());
        super.action(context);
    }

    private static void addChallenge(AuthenticationFlowContext context) {
        AltchaWidgetInjector.inject(context.form(), context.getSession(), context.getAuthenticationSession(),
                context.getAuthenticatorConfig(), LOGIN_FORM_ID);
    }
}
