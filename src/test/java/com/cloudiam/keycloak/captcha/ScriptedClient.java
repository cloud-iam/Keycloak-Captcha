package com.cloudiam.keycloak.captcha;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HexFormat;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * A scripted client that does what a determined bot would: it reads the challenge from the page,
 * solves the proof-of-work itself, and posts the form. One instance is one browser (its own cookies,
 * so its own authentication session).
 */
public class ScriptedClient {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Pattern INJECT_SCRIPT = Pattern.compile("src=\"([^\"]*captcha-inject\\.js\\?[^\"]+)\"");

    private final HttpClient http = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    // Kept by hand: Keycloak marks its cookies Secure, which java.net.CookieManager won't send over plain HTTP.
    private final Map<String, String> cookies = new HashMap<>();

    /** A rendered form: where it posts to, and the challenge it carries. */
    public record Page(String body, String action, String challengeJson) {
    }

    /** Opens a page and reads the form with the given id. */
    public Page open(String url, String formId) {
        return page(get(url).body(), formId);
    }

    /** Follows a link of the current page (such as "Register") and reads the form with the given id. */
    public Page openLink(Page from, String hrefFragment, String formId) {
        Matcher m = Pattern.compile("href=\"([^\"]*" + Pattern.quote(hrefFragment) + "[^\"]*)\"").matcher(from.body());
        if (!m.find()) {
            throw new IllegalStateException("No link containing " + hrefFragment);
        }
        return open(URI.create(from.action()).resolve(unescape(m.group(1))).toString(), formId);
    }

    public HttpResponse<String> post(Page page, Map<String, String> fields) {
        String form = fields.entrySet().stream()
                .map(e -> URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8) + "="
                        + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
        return send(HttpRequest.newBuilder(URI.create(page.action()))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form))
                .build());
    }

    public static Page page(String body, String formId) {
        Matcher action = Pattern.compile("id=\"" + Pattern.quote(formId) + "\"[^>]*?action=\"([^\"]+)\"").matcher(body);
        if (!action.find()) {
            throw new IllegalStateException("No form " + formId + " in page:\n" + body);
        }
        Matcher script = INJECT_SCRIPT.matcher(body);
        String challengeJson = script.find() ? queryParam(unescape(script.group(1)), "challenge") : null;
        return new Page(body, unescape(action.group(1)), challengeJson);
    }

    /** Solves the page's challenge, as the widget does, and returns the value of the {@code altcha} field. */
    public static String solve(Page page) {
        return answer(page, false);
    }

    /** Returns an {@code altcha} value for the page's challenge, with a wrong number. */
    public static String wrongAnswer(Page page) {
        return answer(page, true);
    }

    private static String answer(Page page, boolean wrong) {
        try {
            JsonNode c = MAPPER.readTree(page.challengeJson());
            String salt = c.get("salt").asText();
            String challenge = c.get("challenge").asText();
            int number = search(salt, challenge, c.get("maxnumber").asInt()) + (wrong ? 1 : 0);
            Map<String, Object> solution = new LinkedHashMap<>();
            solution.put("algorithm", c.get("algorithm").asText());
            solution.put("challenge", challenge);
            solution.put("number", number);
            solution.put("salt", salt);
            solution.put("signature", c.get("signature").asText());
            return Base64.getEncoder().encodeToString(MAPPER.writeValueAsBytes(solution));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static int search(String salt, String challenge, int maxnumber) {
        try {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            for (int n = 0; n <= maxnumber; n++) {
                byte[] hash = sha256.digest((salt + n).getBytes(StandardCharsets.UTF_8));
                if (HexFormat.of().formatHex(hash).equals(challenge)) {
                    return n;
                }
            }
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        throw new IllegalStateException("No solution up to " + maxnumber);
    }

    private HttpResponse<String> get(String url) {
        return send(HttpRequest.newBuilder(URI.create(url)).GET().build());
    }

    private HttpResponse<String> send(HttpRequest request) {
        HttpRequest.Builder withCookies = HttpRequest.newBuilder(request, (name, value) -> true);
        if (!cookies.isEmpty()) {
            withCookies.header("Cookie", cookies.entrySet().stream()
                    .map(e -> e.getKey() + "=" + e.getValue())
                    .collect(Collectors.joining("; ")));
        }
        try {
            HttpResponse<String> response = http.send(withCookies.build(), HttpResponse.BodyHandlers.ofString());
            for (String setCookie : response.headers().allValues("Set-Cookie")) {
                String pair = setCookie.split(";", 2)[0];
                int eq = pair.indexOf('=');
                String value = pair.substring(eq + 1);
                if (value.isEmpty() || setCookie.toLowerCase().contains("max-age=0")) {
                    cookies.remove(pair.substring(0, eq));
                } else {
                    cookies.put(pair.substring(0, eq), value);
                }
            }
            return response;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private static String queryParam(String url, String name) {
        for (String pair : URI.create(url).getRawQuery().split("&")) {
            int eq = pair.indexOf('=');
            if (pair.substring(0, eq).equals(name)) {
                return URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
            }
        }
        return null;
    }

    private static String unescape(String html) {
        return html.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'");
    }
}
