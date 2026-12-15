package com.cloudiam.keycloak.captcha;

import com.cloudiam.keycloak.captcha.altcha.AltchaCore;
import jakarta.ws.rs.core.MultivaluedMap;
import org.keycloak.models.AuthenticatorConfigModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.utils.SessionExpiration;
import org.keycloak.sessions.AuthenticationSessionModel;

public final class Captcha {

    static final String AUTH_NOTE_ANSWER = "ciam.captcha.answer";
    static final String AUTH_NOTE_ID = "ciam.captcha.id";
    private static final String SINGLE_USE_PREFIX = "ciam.captcha.used.";

    private Captcha() {
    }

    public static String issue(AuthenticationSessionModel authSession, AuthenticatorConfigModel config) {
        AltchaCore.Challenge challenge = AltchaCore.issue(CaptchaConfigResolver.resolveMaxNumber(config));
        authSession.setAuthNote(AUTH_NOTE_ID, challenge.id());
        authSession.setAuthNote(AUTH_NOTE_ANSWER, challenge.answer());
        return challenge.json();
    }

    public static AltchaCore.VerificationResult verify(KeycloakSession session,
                                                       AuthenticationSessionModel authSession,
                                                       MultivaluedMap<String, String> formData) {
        String id = authSession.getAuthNote(AUTH_NOTE_ID);
        String answer = authSession.getAuthNote(AUTH_NOTE_ANSWER);
        authSession.removeAuthNote(AUTH_NOTE_ID);
        authSession.removeAuthNote(AUTH_NOTE_ANSWER);
        AltchaCore.VerificationResult result =
                AltchaCore.check(formData.getFirst(CaptchaConstants.FORM_FIELD_ALTCHA_RESPONSE), answer);
        if (result.isSuccess() && (id == null || !session.singleUseObjects()
                .putIfAbsent(SINGLE_USE_PREFIX + id, SessionExpiration.getAuthSessionLifespan(authSession.getRealm())))) {
            return AltchaCore.VerificationResult.INVALID;
        }
        return result;
    }
}
