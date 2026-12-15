package com.cloudiam.keycloak.captcha.e2e;

import com.cloudiam.keycloak.captcha.CaptchaFlows;
import com.cloudiam.keycloak.captcha.pages.CaptchaLoginPage;
import com.cloudiam.keycloak.captcha.pages.CaptchaRegistrationPage;
import com.cloudiam.keycloak.captcha.pages.CaptchaResetCredentialsPage;
import dasniko.testcontainers.keycloak.KeycloakContainer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.keycloak.admin.client.Keycloak;
import org.openqa.selenium.Cookie;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.remote.RemoteWebDriver;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.slf4j.Logger;
import org.testcontainers.containers.BindMode;
import org.testcontainers.containers.BrowserWebDriverContainer;
import org.testcontainers.containers.BrowserWebDriverContainer.VncRecordingMode;
import org.testcontainers.containers.Network;
import org.testcontainers.containers.output.Slf4jLogConsumer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.io.File;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import static com.cloudiam.keycloak.captcha.TestConfig.REALM;
import static com.cloudiam.keycloak.captcha.TestConfig.getKeycloakDockerImage;
import static org.assertj.core.api.Assertions.assertThat;
import static org.slf4j.LoggerFactory.getLogger;

/**
 * Browser end-to-end tests for the three CAPTCHA-protected surfaces.
 *
 * <p>Validates, in a real Chrome via {@link BrowserWebDriverContainer} against a real
 * {@link KeycloakContainer} running the extension:
 * <ul>
 *   <li><b>human passes</b>: with JavaScript on, the self-hosted ALTCHA widget solves the
 *       proof-of-work and the flow proceeds (login, reset, registration);</li>
 *   <li><b>bot blocked</b>: with JavaScript off (no widget, no solution submitted), the
 *       flow stays on the challenge — fail-closed;</li>
 *   <li><b>enumeration leak closed</b>: a failed CAPTCHA on registration with an
 *       already-registered email reveals only the CAPTCHA error, never "email exists".</li>
 * </ul>
 *
 * <p>The widget is served same-origin, so the browser never reaches the
 * Internet — the containers run on an isolated {@link Network}.
 */
@Testcontainers
class CaptchaBrowserE2ETest {

    private static final Logger LOGGER = getLogger(CaptchaBrowserE2ETest.class);

    private static final String KEYCLOAK_BASE_URL = "http://keycloak:8080";
    private static final String ACCOUNT_REDIRECT_URI = KEYCLOAK_BASE_URL + "/realms/" + REALM + "/account/";

    /** Existing user (from realm-export.json) — used for login and the enumeration test. */
    private static final String EXISTING_USERNAME = "alice";
    private static final String EXISTING_EMAIL = "alice@test.com";
    private static final String EXISTING_CREDENTIAL = "password";

    // i18n text from messages_en.properties — asserted on rendered pages.
    private static final String MSG_RESPONSE_MISSING = "The CAPTCHA challenge was not completed";
    // Keycloak's message once the reset email step ran (sent or, for an unknown user, silently skipped).
    private static final String MSG_EMAIL_SENT = "You should receive an email shortly";

    private static final Network NETWORK = Network.newNetwork();

    @Container
    private static final KeycloakContainer KEYCLOAK_CONTAINER = new KeycloakContainer(getKeycloakDockerImage())
            .withAdminUsername("admin")
            .withAdminPassword("admin")
            .withLogConsumer(new Slf4jLogConsumer(LOGGER).withSeparateOutputStreams())
            .withStartupTimeout(Duration.ofSeconds(300))
            .withNetwork(NETWORK)
            .withNetworkAliases("keycloak")
            .withDefaultProviderClasses()
            .withRealmImportFile("realm-export.json")
            .withFileSystemBind("target/jacoco-agent", "/jacoco-agent", BindMode.READ_WRITE)
            .withEnv("JAVA_OPTS_APPEND",
                    "-javaagent:/jacoco-agent/org.jacoco.agent-runtime.jar="
                            + "output=tcpserver,address=*,port=6300,dumponexit=false,destfile=/jacoco-agent/jacoco.exec")
            .withEnv("KC_LOG_LEVEL", "INFO,com.cloudiam:TRACE");

    // The build job keeps no video, so CI records nothing; local runs keep the video of a failing test.
    private static final VncRecordingMode RECORDING_MODE =
            System.getenv("CI") != null ? VncRecordingMode.SKIP : VncRecordingMode.RECORD_FAILING;

    @Container
    private static final BrowserWebDriverContainer<?> BROWSER = new BrowserWebDriverContainer<>()
            .withCapabilities(baseChromeOptions())
            .withNetwork(NETWORK)
            .dependsOn(KEYCLOAK_CONTAINER)
            .withRecordingMode(RECORDING_MODE, new File("target"));

    private RemoteWebDriver webDriver;

    @BeforeAll
    static void bindCaptchaFlows() {
        try (Keycloak adminClient = KEYCLOAK_CONTAINER.getKeycloakAdminClient()) {
            CaptchaFlows.bind(adminClient.realm(REALM));
        }
    }

    @AfterAll
    static void tearDown() {
        NETWORK.close();
    }

    @AfterEach
    void quitDriver() {
        if (webDriver != null) {
            webDriver.quit();
            webDriver = null;
        }
    }

    // --- Login -------------------------------------------------------------------------

    @Test
    @DisplayName("Login: human (JS on) solves the PoW silently and logs in")
    void loginHumanPassesWithJavaScript() {
        webDriver = newDriver(true);
        webDriver.get(loginUrl());

        CaptchaLoginPage login = new CaptchaLoginPage(webDriver).assertLoaded();

        // Same-origin widget, no Internet dependency: the page must not reference any CDN.
        String source = webDriver.getPageSource();
        assertThat(source).doesNotContain("jsdelivr").doesNotContain("cdn.");
        assertThat(login.isAltchaWidgetInjected()).isTrue();

        login.signIn(EXISTING_USERNAME, EXISTING_CREDENTIAL);

        assertThat(awaitSsoSession())
                .as("SSO session established after solving the CAPTCHA and logging in")
                .isNotNull();
    }

    @Test
    @DisplayName("Login: bot (JS off) submits no solution and is blocked")
    void loginBotBlockedWithoutJavaScript() {
        webDriver = newDriver(false);
        webDriver.get(loginUrl());

        CaptchaLoginPage login = new CaptchaLoginPage(webDriver).assertLoaded();
        assertThat(login.isAltchaWidgetInjected()).as("no JS -> no injected widget").isFalse();

        login.signIn(EXISTING_USERNAME, EXISTING_CREDENTIAL);

        new CaptchaLoginPage(webDriver).assertLoaded();
        assertThat(webDriver.getCurrentUrl()).doesNotContain("/realms/" + REALM + "/account");
        assertThat(webDriver.getPageSource()).contains(MSG_RESPONSE_MISSING);
    }

    // --- Reset credentials -------------------------------------------------------------

    @Test
    @DisplayName("Reset: human (JS on) solves the PoW silently and the reset email step runs")
    void resetHumanPassesWithJavaScript() {
        webDriver = newDriver(true);
        webDriver.get(loginUrl());
        new CaptchaLoginPage(webDriver).assertLoaded().goToResetCredentials();

        CaptchaResetCredentialsPage reset = new CaptchaResetCredentialsPage(webDriver).assertLoaded();
        assertThat(reset.isAltchaWidgetInjected()).isTrue();
        reset.submit("nobody");

        reset.waitUntilSubmitted();
        assertThat(webDriver.getPageSource()).contains(MSG_EMAIL_SENT);
    }

    @Test
    @DisplayName("Reset: bot (JS off) submits no solution and is blocked")
    void resetBotBlockedWithoutJavaScript() {
        webDriver = newDriver(false);
        webDriver.get(loginUrl());
        new CaptchaLoginPage(webDriver).assertLoaded().goToResetCredentials();

        CaptchaResetCredentialsPage reset = new CaptchaResetCredentialsPage(webDriver).assertLoaded();
        reset.submit("nobody");

        new CaptchaResetCredentialsPage(webDriver).assertLoaded();
        assertThat(webDriver.getPageSource()).contains(MSG_RESPONSE_MISSING).doesNotContain(MSG_EMAIL_SENT);
    }

    // --- Registration ------------------------------------------------------------------

    @Test
    @DisplayName("Registration: human (JS on) solves the PoW and the account is created")
    void registrationHumanPassesWithJavaScript() {
        webDriver = newDriver(true);
        webDriver.get(loginUrl());
        new CaptchaLoginPage(webDriver).assertLoaded().goToRegistration();

        new CaptchaRegistrationPage(webDriver).assertLoaded()
                .register("Bob", "New", "bob.new@test.com", "bobnew", "Sup3rSecret!");

        assertThat(awaitSsoSession())
                .as("SSO session established after solving the CAPTCHA and registering")
                .isNotNull();
    }

    @Test
    @DisplayName("Registration: failed CAPTCHA on an existing email does not leak 'email exists'")
    void registrationEnumerationLeakClosedWithoutJavaScript() {
        webDriver = newDriver(false);
        webDriver.get(loginUrl());
        new CaptchaLoginPage(webDriver).assertLoaded().goToRegistration();

        CaptchaRegistrationPage registration = new CaptchaRegistrationPage(webDriver).assertLoaded();
        assertThat(registration.isAltchaWidgetInjected()).as("no JS -> no injected widget").isFalse();

        registration.register("Mallory", "Bot", EXISTING_EMAIL, "mallorybot", "Sup3rSecret!");

        new CaptchaRegistrationPage(webDriver).assertLoaded();
        String source = webDriver.getPageSource();
        assertThat(source).contains(MSG_RESPONSE_MISSING);
        assertThat(source).doesNotContain("already associated with an existing account");
    }

    // --- helpers -----------------------------------------------------------------------

    private static final java.util.concurrent.atomic.AtomicInteger DRIVER_SEQ =
            new java.util.concurrent.atomic.AtomicInteger();

    private static ChromeOptions baseChromeOptions() {
        ChromeOptions options = new ChromeOptions();
        options.addArguments("--no-sandbox", "--disable-dev-shm-usage");
        return options;
    }

    private RemoteWebDriver newDriver(boolean javaScriptEnabled) {
        ChromeOptions options = baseChromeOptions();
        // ALTCHA's proof-of-work uses Web Crypto (crypto.subtle), which browsers expose only in
        // a "secure context". The container is reached over http://keycloak:8080 (non-localhost
        // HTTP), so we whitelist that origin as secure for the test; in production Keycloak is
        // served over HTTPS, which is a secure context out of the box.
        options.addArguments(
                "--unsafely-treat-insecure-origin-as-secure=" + KEYCLOAK_BASE_URL,
                "--user-data-dir=/tmp/ciam-captcha-e2e-" + DRIVER_SEQ.incrementAndGet());
        if (!javaScriptEnabled) {
            Map<String, Object> prefs = new HashMap<>();
            prefs.put("profile.managed_default_content_settings.javascript", 2);
            options.setExperimentalOption("prefs", prefs);
        }
        RemoteWebDriver driver = new RemoteWebDriver(BROWSER.getSeleniumAddress(), options);
        driver.manage().timeouts().implicitlyWait(Duration.ofSeconds(3));
        driver.manage().deleteAllCookies();
        return driver;
    }

    /**
     * OIDC authorization endpoint for the {@code account} client (no PKCE required, unlike
     * {@code account-console}), so the login form renders server-side even with JS off.
     */
    private static String loginUrl() {
        String redirect = URLEncoder.encode(ACCOUNT_REDIRECT_URI, StandardCharsets.UTF_8);
        return KEYCLOAK_BASE_URL + "/realms/" + REALM + "/protocol/openid-connect/auth"
                + "?client_id=account&redirect_uri=" + redirect
                + "&response_type=code&scope=openid";
    }

    /**
     * Waits until the browser holds a Keycloak SSO session (the {@code KEYCLOAK_IDENTITY}
     * cookie), i.e. authentication succeeded, and returns that cookie.
     *
     * <p>We assert on the SSO cookie rather than on the account console URL. Keycloak 26.7.0
     * hardened {@code RedirectUtils} to reject a {@code redirect_uri} that itself carries OIDC
     * response params (code/state/iss). Over plain HTTP the account-console SPA re-initiates
     * login with exactly such a dirty {@code redirect_uri} (built from
     * {@code window.location.href}, which still holds {@code ?code=...}), so the browser comes
     * to rest on a Keycloak error page instead of a clean {@code /account} URL. The SSO cookie,
     * set the moment the user authenticates and unaffected by the rejected re-login, is a
     * stable, redirect-target-independent proof of success. Production serves Keycloak over
     * HTTPS, where the account console settles normally.
     */
    private Cookie awaitSsoSession() {
        return new WebDriverWait(webDriver, Duration.ofSeconds(30))
                .until(driver -> driver.manage().getCookieNamed("KEYCLOAK_IDENTITY"));
    }
}
