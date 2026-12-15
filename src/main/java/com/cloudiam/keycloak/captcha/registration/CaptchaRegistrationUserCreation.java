package com.cloudiam.keycloak.captcha.registration;

import com.cloudiam.keycloak.captcha.Captcha;
import com.cloudiam.keycloak.captcha.CaptchaConfigProperties;
import com.cloudiam.keycloak.captcha.CaptchaConstants;
import com.cloudiam.keycloak.captcha.altcha.AltchaCore;
import com.cloudiam.keycloak.captcha.altcha.AltchaWidgetInjector;
import jakarta.ws.rs.core.MultivaluedMap;
import org.jboss.logging.Logger;
import org.keycloak.authentication.FormAction;
import org.keycloak.authentication.FormContext;
import org.keycloak.authentication.ValidationContext;
import org.keycloak.authentication.authenticators.browser.AbstractUsernameFormAuthenticator;
import org.keycloak.authentication.forms.RegistrationUserCreation;
import org.keycloak.forms.login.LoginFormsProvider;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.utils.FormMessage;
import org.keycloak.provider.ProviderConfigProperty;

import java.util.ArrayList;
import java.util.List;

public class CaptchaRegistrationUserCreation extends RegistrationUserCreation {

    private static final Logger LOGGER = Logger.getLogger(CaptchaRegistrationUserCreation.class);

    public static final String PROVIDER_ID = "ciam-captcha-reg-user-creation";

    static final String REGISTRATION_FORM_ID = "kc-register-form";

    @Override
    public String getId() {
        return PROVIDER_ID;
    }

    @Override
    public String getDisplayType() {
        return "CAPTCHA Registration User Creation";
    }

    @Override
    public String getHelpText() {
        return "Replaces Registration User Creation: also checks an invisible ALTCHA proof-of-work, "
                + "before the username and email are checked.";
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
    public FormAction create(KeycloakSession session) {
        return this;
    }

    @Override
    public void buildPage(FormContext context, LoginFormsProvider form) {
        super.buildPage(context, form);
        AltchaWidgetInjector.inject(form, context.getSession(), context.getAuthenticationSession(),
                context.getAuthenticatorConfig(), REGISTRATION_FORM_ID);
        LOGGER.debugf("ALTCHA challenge issued (surface=registration, realm=%s)",
                context.getRealm().getName());
    }

    @Override
    public void validate(ValidationContext context) {
        // Registering isn't a login: Keycloak would count this form's errors against the user named in the session
        context.getAuthenticationSession().removeAuthNote(AbstractUsernameFormAuthenticator.ATTEMPTED_USERNAME);
        MultivaluedMap<String, String> formData = context.getHttpRequest().getDecodedFormParameters();
        AltchaCore.VerificationResult result = Captcha.verify(context.getSession(), context.getAuthenticationSession(), formData);
        // Otherwise Keycloak stores it on the new user as an attribute
        formData.remove(CaptchaConstants.FORM_FIELD_ALTCHA_RESPONSE);

        if (!result.isSuccess()) {
            LOGGER.debugf("ALTCHA verification failed (surface=registration, realm=%s, cause=%s)",
                    context.getRealm().getName(), result);
            failWithCaptchaError(context, formData, CaptchaConstants.messageKeyFor(result));
            return;
        }

        LOGGER.debugf("ALTCHA verification ok (surface=registration, realm=%s)",
                context.getRealm().getName());
        super.validate(context);
    }

    private void failWithCaptchaError(ValidationContext context,
                                      MultivaluedMap<String, String> formData,
                                      String messageKey) {
        List<FormMessage> errors = new ArrayList<>();
        errors.add(new FormMessage(null, messageKey));
        context.validationError(formData, errors);
        context.excludeOtherErrors();
        context.error(CaptchaConstants.EVENT_ERROR);
    }
}
