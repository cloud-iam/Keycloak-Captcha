package com.cloudiam.keycloak.captcha;

import dasniko.testcontainers.keycloak.KeycloakContainer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.representations.idm.EventRepresentation;
import org.keycloak.representations.idm.RealmRepresentation;
import org.keycloak.representations.idm.UserRepresentation;
import org.keycloak.representations.userprofile.config.UPConfig;
import org.slf4j.Logger;
import org.testcontainers.containers.BindMode;
import org.testcontainers.containers.output.Slf4jLogConsumer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.net.URLEncoder;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.cloudiam.keycloak.captcha.TestConfig.REALM;
import static com.cloudiam.keycloak.captcha.TestConfig.getKeycloakDockerImage;
import static org.assertj.core.api.Assertions.assertThat;
import static org.slf4j.LoggerFactory.getLogger;

/**
 * What a bot that solves the proof-of-work itself can and cannot do: each solution is good for one
 * attempt, in the session it was issued to.
 */
@Testcontainers
class CaptchaChallengeTest {

    private static final Logger LOGGER = getLogger(CaptchaChallengeTest.class);

    private static final String LOGIN_FORM = "kc-form-login";
    private static final String REGISTER_FORM = "kc-register-form";
    private static final String RESET_FORM = "kc-reset-password-form";
    private static final String MISSING_USERNAME = "Please specify username";
    private static final String CAPTCHA_FAILED = "CAPTCHA verification failed";
    private static final String MISSING_SOLUTION = "The CAPTCHA challenge was not completed";
    private static final String BAD_CREDENTIALS = "Invalid username or password";
    private static final String EMAIL_EXISTS = "already associated with an existing account";

    @Container
    private static final KeycloakContainer KEYCLOAK_CONTAINER = new KeycloakContainer(getKeycloakDockerImage())
            .withLogConsumer(new Slf4jLogConsumer(LOGGER).withSeparateOutputStreams())
            .withStartupTimeout(Duration.ofSeconds(300))
            .withDefaultProviderClasses()
            .withRealmImportFile("realm-export.json")
            .withFileSystemBind("target/jacoco-agent", "/jacoco-agent", BindMode.READ_WRITE)
            .withEnv("JAVA_OPTS_APPEND",
                    "-javaagent:/jacoco-agent/org.jacoco.agent-runtime.jar="
                            + "output=tcpserver,address=*,port=6300,dumponexit=false,destfile=/jacoco-agent/jacoco.exec")
            .withEnv("KC_LOG_LEVEL", "INFO,com.cloudiam:DEBUG");

    @BeforeAll
    static void bindCaptchaFlows() {
        try (Keycloak admin = KEYCLOAK_CONTAINER.getKeycloakAdminClient()) {
            CaptchaFlows.bind(admin.realm(REALM));
            RealmRepresentation rep = admin.realm(REALM).toRepresentation();
            rep.setEventsEnabled(true);
            admin.realm(REALM).update(rep);
        }
    }

    @Test
    @DisplayName("Registration: the solution isn't stored on the new user")
    void registrationDoesNotStoreTheSolution() {
        try (Keycloak admin = KEYCLOAK_CONTAINER.getKeycloakAdminClient()) {
            RealmResource realm = admin.realm(REALM);
            UPConfig profile = realm.users().userProfile().getConfiguration();
            UPConfig.UnmanagedAttributePolicy policy = profile.getUnmanagedAttributePolicy();
            profile.setUnmanagedAttributePolicy(UPConfig.UnmanagedAttributePolicy.ENABLED);
            realm.users().userProfile().update(profile);
            try {
                ScriptedClient client = new ScriptedClient();
                ScriptedClient.Page login = client.open(loginUrl(), LOGIN_FORM);
                ScriptedClient.Page register = client.openLink(login, "login-actions/registration", REGISTER_FORM);
                HttpResponse<String> created = client.post(register,
                        registration("attr@test.com", "attr", ScriptedClient.solve(register)));
                assertLoggedIn(created);

                UserRepresentation user = realm.users().searchByUsername("attr", true).get(0);
                Map<String, List<String>> attributes = realm.users().get(user.getId()).toRepresentation().getAttributes();
                assertThat(attributes == null ? Map.of() : attributes)
                        .doesNotContainKey(CaptchaConstants.FORM_FIELD_ALTCHA_RESPONSE);
            } finally {
                profile.setUnmanagedAttributePolicy(policy);
                realm.users().userProfile().update(profile);
            }
        }
    }

    @Test
    @DisplayName("A failed proof-of-work never counts as a login failure of the user named in the session")
    void failedCaptchaNeverCountsAgainstAUser() {
        try (Keycloak admin = KEYCLOAK_CONTAINER.getKeycloakAdminClient()) {
            RealmResource realm = admin.realm(REALM);
            setBruteForceProtection(realm, true);
            try {
                String alice = realm.users().searchByUsername("alice", true).get(0).getId();
                ScriptedClient client = new ScriptedClient();
                ScriptedClient.Page login = client.open(loginUrl() + "&login_hint=alice", LOGIN_FORM);
                HttpResponse<String> wrongPassword = client.post(login, login("wrong-password", ScriptedClient.solve(login)));
                assertThat(wrongPassword.body()).contains(BAD_CREDENTIALS);
                login = ScriptedClient.page(wrongPassword.body(), LOGIN_FORM);
                Object failures = realm.attackDetection().bruteForceUserStatus(alice).get("numFailures");

                login = postWithoutSolution(client, login, LOGIN_FORM, Map.of("username", "alice", "password", "x"));
                ScriptedClient.Page reset = client.openLink(login, "login-actions/reset-credentials", RESET_FORM);
                postWithoutSolution(client, reset, RESET_FORM, Map.of("username", "alice"));
                ScriptedClient.Page register = client.openLink(login, "login-actions/registration", REGISTER_FORM);
                Map<String, String> fields = new HashMap<>(registration("bf@test.com", "bf", ""));
                fields.remove("altcha");
                postWithoutSolution(client, register, REGISTER_FORM, fields);

                assertThat(realm.attackDetection().bruteForceUserStatus(alice).get("numFailures")).isEqualTo(failures);
            } finally {
                realm.attackDetection().clearAllBruteForce();
                setBruteForceProtection(realm, false);
            }
        }
    }

    @Test
    @DisplayName("Each surface records a failed proof-of-work as a Keycloak error event")
    void failuresAreRecordedAsEvents() {
        ScriptedClient client = new ScriptedClient();
        ScriptedClient.Page login = client.open(loginUrl(), LOGIN_FORM);
        assertRejected(client.post(login, login("password", ScriptedClient.wrongAnswer(login))));

        ScriptedClient.Page reset = client.openLink(login, "login-actions/reset-credentials", RESET_FORM);
        assertRejected(client.post(reset, Map.of("username", "alice", "altcha", ScriptedClient.wrongAnswer(reset))));

        ScriptedClient.Page register = client.openLink(login, "login-actions/registration", REGISTER_FORM);
        assertRejected(client.post(register,
                registration("x@test.com", "x", ScriptedClient.wrongAnswer(register))));

        try (Keycloak admin = KEYCLOAK_CONTAINER.getKeycloakAdminClient()) {
            assertThat(admin.realm(REALM).getEvents(null, null, null, null, null, null, 0, 1000))
                    .filteredOn(e -> CaptchaConstants.EVENT_ERROR.equals(e.getError()))
                    .extracting(EventRepresentation::getType)
                    .contains("LOGIN_ERROR", "RESET_PASSWORD_ERROR", "REGISTER_ERROR");
        }
    }

    @Test
    @DisplayName("Login: a solved challenge lets the user in")
    void solvedChallengeLogsIn() {
        ScriptedClient client = new ScriptedClient();
        ScriptedClient.Page page = client.open(loginUrl(), LOGIN_FORM);

        HttpResponse<String> response = client.post(page, login("password", ScriptedClient.solve(page)));

        assertLoggedIn(response);
    }

    @Test
    @DisplayName("Login: a solved challenge can't be used twice")
    void solvedChallengeCannotBeReplayed() {
        ScriptedClient client = new ScriptedClient();
        ScriptedClient.Page page = client.open(loginUrl(), LOGIN_FORM);
        String solution = ScriptedClient.solve(page);

        HttpResponse<String> first = client.post(page, login("wrong-password", solution));
        assertThat(first.body()).contains(BAD_CREDENTIALS);

        HttpResponse<String> replay = client.post(ScriptedClient.page(first.body(), LOGIN_FORM),
                login("password", solution));
        assertRejected(replay);
    }

    @Test
    @DisplayName("Login: after a wrong password, the page carries a new challenge and the user can retry")
    void userCanRetryAfterWrongPassword() {
        ScriptedClient client = new ScriptedClient();
        ScriptedClient.Page page = client.open(loginUrl(), LOGIN_FORM);

        HttpResponse<String> wrong = client.post(page, login("wrong-password", ScriptedClient.solve(page)));
        assertThat(wrong.body()).contains(BAD_CREDENTIALS);

        ScriptedClient.Page retry = ScriptedClient.page(wrong.body(), LOGIN_FORM);
        assertThat(retry.challengeJson()).isNotNull().isNotEqualTo(page.challengeJson());
        assertLoggedIn(client.post(retry, login("password", ScriptedClient.solve(retry))));
    }

    @Test
    @DisplayName("Login: a challenge solved in one session is refused in another")
    void solutionFromAnotherSessionIsRejected() {
        ScriptedClient solver = new ScriptedClient();
        String solution = ScriptedClient.solve(solver.open(loginUrl(), LOGIN_FORM));

        ScriptedClient other = new ScriptedClient();
        HttpResponse<String> response = other.post(other.open(loginUrl(), LOGIN_FORM), login("password", solution));

        assertRejected(response);
    }

    @Test
    @DisplayName("Login: a wrong answer uses the challenge up")
    void wrongAnswerUsesUpTheChallenge() {
        ScriptedClient client = new ScriptedClient();
        ScriptedClient.Page page = client.open(loginUrl(), LOGIN_FORM);

        HttpResponse<String> wrong = client.post(page, login("password", ScriptedClient.wrongAnswer(page)));
        assertRejected(wrong);

        HttpResponse<String> late = client.post(ScriptedClient.page(wrong.body(), LOGIN_FORM),
                login("password", ScriptedClient.solve(page)));
        assertRejected(late);
    }

    @Test
    @DisplayName("Reset: a solved challenge gets past the form, once")
    void resetSolutionWorksOnce() {
        ScriptedClient client = new ScriptedClient();
        ScriptedClient.Page loginPage = client.open(loginUrl(), LOGIN_FORM);
        ScriptedClient.Page page = client.openLink(loginPage, "login-actions/reset-credentials", RESET_FORM);
        String solution = ScriptedClient.solve(page);

        HttpResponse<String> noUsername = client.post(page, Map.of("username", "", "altcha", solution));
        assertThat(noUsername.body()).contains(MISSING_USERNAME).doesNotContain(CAPTCHA_FAILED);

        HttpResponse<String> replay = client.post(ScriptedClient.page(noUsername.body(), RESET_FORM),
                Map.of("username", "alice", "altcha", solution));
        assertRejected(replay);
    }

    @Test
    @DisplayName("Registration: one solution can't be used to test several emails")
    void registrationSolutionCannotBeReplayed() {
        ScriptedClient client = new ScriptedClient();
        ScriptedClient.Page loginPage = client.open(loginUrl(), LOGIN_FORM);
        ScriptedClient.Page page = client.openLink(loginPage, "login-actions/registration", REGISTER_FORM);
        String solution = ScriptedClient.solve(page);

        HttpResponse<String> first = client.post(page, registration("alice@test.com", "mallory1", solution));
        assertThat(first.body()).contains(EMAIL_EXISTS);

        HttpResponse<String> replay = client.post(ScriptedClient.page(first.body(), REGISTER_FORM),
                registration("someone@test.com", "mallory2", solution));
        assertThat(replay.body()).contains(CAPTCHA_FAILED).doesNotContain(EMAIL_EXISTS);
    }

    private static Map<String, String> login(String password, String altcha) {
        return Map.of("username", "alice", "password", password, "credentialId", "", "altcha", altcha);
    }

    private static Map<String, String> registration(String email, String username, String altcha) {
        return Map.of("firstName", "Mallory", "lastName", "Bot", "email", email, "username", username,
                "password", "Sup3rSecret!", "password-confirm", "Sup3rSecret!", "altcha", altcha);
    }

    private static ScriptedClient.Page postWithoutSolution(ScriptedClient client, ScriptedClient.Page page,
                                                            String formId, Map<String, String> fields) {
        for (int i = 0; i < 3; i++) {
            HttpResponse<String> response = client.post(page, fields);
            assertThat(response.body()).contains(MISSING_SOLUTION);
            page = ScriptedClient.page(response.body(), formId);
        }
        return page;
    }

    private static void setBruteForceProtection(RealmResource realm, boolean enabled) {
        RealmRepresentation rep = realm.toRepresentation();
        rep.setBruteForceProtected(enabled);
        realm.update(rep);
    }

    private static void assertLoggedIn(HttpResponse<String> response) {
        assertThat(response.statusCode()).isEqualTo(302);
        assertThat(response.headers().firstValue("Location")).hasValueSatisfying(l -> assertThat(l).contains("code="));
    }

    private static void assertRejected(HttpResponse<String> response) {
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains(CAPTCHA_FAILED);
    }

    private static String loginUrl() {
        String redirect = URLEncoder.encode(KEYCLOAK_CONTAINER.getAuthServerUrl() + "/realms/" + REALM + "/account/",
                StandardCharsets.UTF_8);
        return KEYCLOAK_CONTAINER.getAuthServerUrl() + "/realms/" + REALM + "/protocol/openid-connect/auth"
                + "?client_id=account&redirect_uri=" + redirect + "&response_type=code&scope=openid";
    }
}
