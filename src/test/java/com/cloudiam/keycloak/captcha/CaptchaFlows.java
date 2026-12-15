package com.cloudiam.keycloak.captcha;

import org.keycloak.admin.client.resource.AuthenticationManagementResource;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.representations.idm.AuthenticationExecutionInfoRepresentation;
import org.keycloak.representations.idm.RealmRepresentation;

import java.util.List;
import java.util.Map;

/**
 * Sets up the realm the way the README tells admins to: copy Keycloak's built-in flows, put the
 * CAPTCHA steps in the copies, and bind them. Everything else in the built-in flows (cookie, 2FA,
 * identity provider redirector...) is kept.
 */
public final class CaptchaFlows {

    public static final String BROWSER = "captcha browser";
    public static final String RESET = "captcha reset credentials";
    public static final String REGISTRATION = "captcha registration";

    private CaptchaFlows() {
    }

    public static void bind(RealmResource realm) {
        AuthenticationManagementResource flows = realm.flows();
        copy(flows, "browser", BROWSER);
        replace(flows, BROWSER, "auth-username-password-form", "ciam-captcha-username-password");
        copy(flows, "reset credentials", RESET);
        replace(flows, RESET, "reset-credentials-choose-user", "ciam-captcha-reset-credentials");
        copy(flows, "registration", REGISTRATION);
        replace(flows, REGISTRATION, "registration-user-creation", "ciam-captcha-reg-user-creation");

        RealmRepresentation rep = realm.toRepresentation();
        rep.setBrowserFlow(BROWSER);
        rep.setResetCredentialsFlow(RESET);
        rep.setRegistrationFlow(REGISTRATION);
        realm.update(rep);
    }

    private static void copy(AuthenticationManagementResource flows, String builtIn, String alias) {
        flows.copy(builtIn, Map.of("newName", alias)).close();
    }

    /** Replaces a step of the flow with ours, at the same place and with the same requirement. */
    private static void replace(AuthenticationManagementResource flows, String flow, String builtIn, String ours) {
        AuthenticationExecutionInfoRepresentation target = find(flows.getExecutions(flow), builtIn);
        String parent = parentAlias(flow, flows.getExecutions(flow), target);
        flows.removeExecution(target.getId());
        add(flows, flow, parent, ours, target.getIndex(), target.getRequirement());
    }

    private static void add(AuthenticationManagementResource flows, String flow, String parent, String provider,
                            int index, String requirement) {
        flows.addExecution(parent, Map.of("provider", provider));
        AuthenticationExecutionInfoRepresentation added = find(flows.getExecutions(flow), provider);
        while (added.getIndex() > index) {
            flows.raisePriority(added.getId());
            added = find(flows.getExecutions(flow), provider);
        }
        added.setRequirement(requirement);
        flows.updateExecutions(parent, added);
    }

    private static AuthenticationExecutionInfoRepresentation find(
            List<AuthenticationExecutionInfoRepresentation> executions, String provider) {
        return executions.stream()
                .filter(e -> provider.equals(e.getProviderId()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No step " + provider));
    }

    /** The alias of the (sub)flow holding the execution: the closest flow above it, one level up. */
    private static String parentAlias(String flow, List<AuthenticationExecutionInfoRepresentation> executions,
                                      AuthenticationExecutionInfoRepresentation execution) {
        int position = executions.indexOf(executions.stream()
                .filter(e -> e.getId().equals(execution.getId())).findFirst().orElseThrow());
        for (int i = position - 1; i >= 0; i--) {
            AuthenticationExecutionInfoRepresentation candidate = executions.get(i);
            if (candidate.getLevel() == execution.getLevel() - 1 && Boolean.TRUE.equals(candidate.getAuthenticationFlow())) {
                return candidate.getDisplayName();
            }
        }
        return flow;
    }
}
