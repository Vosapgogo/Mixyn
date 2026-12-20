package com.mixyn.user;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.mixyn.common.ApiException;

/**
 * Asks Google to check the token (its tokeninfo address checks the signature and the expiry), then makes
 * sure the token was made for Mixyn's own client ID and carries an email Google has verified.
 */
@Component
public class GoogleTokenVerifier implements GoogleVerifier {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    private static final Set<String> ISSUERS = Set.of("accounts.google.com", "https://accounts.google.com");

    private final String clientId;
    private final RestClient client;

    public GoogleTokenVerifier(@Value("${mixyn.google-client-id:}") String clientId) {
        this.clientId = clientId == null ? "" : clientId.trim();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(TIMEOUT).build());
        factory.setReadTimeout(TIMEOUT);
        this.client = RestClient.builder().baseUrl("https://oauth2.googleapis.com").requestFactory(factory).build();
    }

    @Override
    public boolean enabled() {
        return !clientId.isEmpty();
    }

    @Override
    @SuppressWarnings("unchecked")
    public Identity verify(String idToken) {
        if (!enabled()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "google_unavailable",
                    "Signing in with Google isn't set up on this server");
        }
        Map<String, Object> claims;
        try {
            claims = client.get().uri(uri -> uri.path("/tokeninfo").queryParam("id_token", idToken).build())
                    .retrieve().body(Map.class);
        } catch (RestClientException e) {
            throw invalid();
        }
        if (claims == null) {
            throw invalid();
        }
        return check(claims, clientId);
    }

    /** The checks on what Google answered; separate so they can be tested without Google. */
    static Identity check(Map<String, Object> claims, String clientId) {
        String sub = text(claims, "sub");
        String email = text(claims, "email");
        boolean ok = clientId.equals(text(claims, "aud")) && ISSUERS.contains(text(claims, "iss"))
                && "true".equals(text(claims, "email_verified")) && !sub.isEmpty() && !email.isEmpty()
                && sub.length() <= 40;
        if (!ok) {
            throw invalid();
        }
        String name = text(claims, "name");
        return new Identity(sub, email.toLowerCase(java.util.Locale.ROOT), name.isEmpty() ? email.split("@")[0] : name);
    }

    private static String text(Map<String, Object> claims, String key) {
        Object value = claims.get(key);
        return value == null ? "" : value.toString();
    }

    private static ApiException invalid() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "invalid_google_token",
                "Google sign-in didn't work. Try again.");
    }
}
