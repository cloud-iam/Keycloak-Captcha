package com.cloudiam.keycloak.captcha.altcha;

import com.cloudiam.keycloak.captcha.Captcha;
import org.keycloak.forms.login.LoginFormsProvider;
import org.keycloak.models.AuthenticatorConfigModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.services.Urls;
import org.keycloak.sessions.AuthenticationSessionModel;
import org.keycloak.theme.Theme;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Issues a fresh ALTCHA challenge for the given realm/config and registers two
 * scripts on the rendered page: the self-hosted ALTCHA widget bundle (same-origin) and the
 * {@code captcha-inject.js} bootstrap that appends a hidden {@code <altcha-widget>}
 * into the targeted form. The widget computes the proof-of-work silently as the user
 * types and fills the hidden {@code altcha} input, so the original submit ships the
 * solution along with the user's credentials in a single round-trip.
 *
 * The bootstrap is served as a plain, same-origin static resource (no base64
 * {@code data:} URI): only the per-request data, the public challenge JSON and the
 * target form id, is passed as query parameters on the script URL, so the executable
 * logic stays auditable in the JAR rather than hidden in an encoded payload.
 */
public final class AltchaWidgetInjector {

    private static final String WIDGET_SCRIPT_PATH = "/altcha/altcha.umd.min.js";
    private static final String INJECT_SCRIPT_PATH = "/altcha/captcha-inject.js";

    private AltchaWidgetInjector() {
    }

    public static void inject(LoginFormsProvider form,
                              KeycloakSession session,
                              AuthenticationSessionModel authSession,
                              AuthenticatorConfigModel config,
                              String targetFormId) {
        String challengeJson = Captcha.issue(authSession, config);

        form.addScript(themeResourcesPath(session) + WIDGET_SCRIPT_PATH);
        form.addScript(buildInjectScriptUrl(session, challengeJson, targetFormId));
    }

    private static String buildInjectScriptUrl(KeycloakSession session, String challengeJson, String targetFormId) {
        return themeResourcesPath(session) + INJECT_SCRIPT_PATH
                + "?form=" + URLEncoder.encode(targetFormId, StandardCharsets.UTF_8)
                + "&challenge=" + URLEncoder.encode(challengeJson, StandardCharsets.UTF_8);
    }

    /**
     * Mirrors what {@code ${url.resourcesPath}} resolves to in FreeMarker templates:
     * {@code <themeRoot>/<themeType>/<themeName>}. Login and registration pages are
     * served by the realm's login theme.
     */
    private static String themeResourcesPath(KeycloakSession session) {
        try {
            Theme theme = session.theme().getTheme(Theme.Type.LOGIN);
            URI baseUri = session.getContext().getUri().getBaseUri();
            return Urls.themeRoot(baseUri).getPath()
                    + "/" + theme.getType().toString().toLowerCase(Locale.ROOT)
                    + "/" + theme.getName();
        } catch (IOException e) {
            throw new IllegalStateException("Unable to resolve the login theme for the ALTCHA inject script URL", e);
        }
    }
}
