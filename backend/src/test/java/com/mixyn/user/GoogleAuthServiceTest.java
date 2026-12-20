package com.mixyn.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import com.mixyn.common.ApiException;
import com.mixyn.user.GoogleVerifier.Identity;
import com.mixyn.user.UserDtos.AuthResponse;
import com.mixyn.user.UserDtos.GoogleRequest;

/** Signing in with Google: who gets in, who is asked for more, and what a bad token does. No Spring, no Google. */
class GoogleAuthServiceTest {

    private static final Identity KOKO = new Identity("sub-1", "koko@example.com", "Koko");

    private final GoogleVerifier google = mock(GoogleVerifier.class);
    private final UserRepository users = mock(UserRepository.class);
    private final SessionRepository sessions = mock(SessionRepository.class);
    private final AuthService auth = new AuthService(users, sessions);
    private final GoogleAuthService service = new GoogleAuthService(google, users, auth, new AttemptLimiter());

    @BeforeEach
    void setUp() {
        when(google.verify("token")).thenReturn(KOKO);
        when(users.save(any(User.class))).thenAnswer(call -> call.getArgument(0));
    }

    private static GoogleRequest request(String password, String city, Boolean adult) {
        return new GoogleRequest("token", password, city, "Ukraine", city == null ? null : 50.45,
                city == null ? null : 30.52, adult);
    }

    @Test
    void aPersonGoogleKnowsGetsIn() {
        User user = new User("Koko", "koko@example.com", null, "Kyiv", "Ukraine", 50.45, 30.52);
        when(users.findByGoogleSub("sub-1")).thenReturn(Optional.of(user));

        AuthResponse answer = service.signIn(request(null, null, null), "1.2.3.4");

        assertEquals("koko@example.com", answer.user().email());
        verify(sessions).save(any());
    }

    @Test
    void aNewEmailIsAskedForTheCityAndAge() {
        ApiException asked = assertThrows(ApiException.class, () -> service.signIn(request(null, null, null), "1.2.3.4"));

        assertEquals(HttpStatus.CONFLICT, asked.getStatus());
        assertEquals("google_needs_details", asked.getCode());
        verify(users, never()).save(any());
    }

    @Test
    void aNewAccountHasNoPasswordAndNeedsToBeAdult() {
        assertThrows(ApiException.class, () -> service.signIn(request(null, "Kyiv", false), "1.2.3.4"));

        AuthResponse answer = service.signIn(request(null, "Kyiv", true), "1.2.3.4");

        assertEquals("Koko", answer.user().name());
        assertEquals(false, answer.user().hasPassword());
    }

    @Test
    void anExistingEmailNeedsItsPasswordToConnect() {
        User user = new User("Koko", "koko@example.com", new BCryptPasswordEncoder().encode("old-password"),
                "Kyiv", "Ukraine", 50.45, 30.52);
        when(users.findByEmail("koko@example.com")).thenReturn(Optional.of(user));

        ApiException asked = assertThrows(ApiException.class, () -> service.signIn(request(null, null, null), "1.2.3.4"));
        assertEquals("google_needs_password", asked.getCode());
        assertNull(user.getGoogleSub());

        ApiException wrong = assertThrows(ApiException.class,
                () -> service.signIn(request("not-it-at-all", null, null), "1.2.3.4"));
        assertEquals("invalid_credentials", wrong.getCode());
        assertNull(user.getGoogleSub());

        AuthResponse answer = service.signIn(request("old-password", null, null), "1.2.3.4");
        assertEquals("sub-1", user.getGoogleSub());
        assertEquals(true, answer.user().hasPassword());
    }

    @Test
    void anAccountMadeWithGoogleCantBeEnteredWithAPassword() {
        User user = new User("Koko", "koko@example.com", null, "Kyiv", "Ukraine", 50.45, 30.52);
        when(users.findByEmail("koko@example.com")).thenReturn(Optional.of(user));

        ApiException refused = assertThrows(ApiException.class, () -> auth.login("koko@example.com", "anything-at-all"));

        assertEquals("invalid_credentials", refused.getCode());
    }

    @Test
    void tokenChecksAcceptOnlyMixynsOwnVerifiedTokens() {
        Map<String, Object> good = Map.of("aud", "client", "iss", "https://accounts.google.com", "sub", "42",
                "email", "Koko@Example.com", "email_verified", "true", "name", "Koko");

        assertEquals("koko@example.com", GoogleTokenVerifier.check(good, "client").email());
        assertThrows(ApiException.class, () -> GoogleTokenVerifier.check(good, "another-client"));
        assertThrows(ApiException.class, () -> GoogleTokenVerifier.check(
                Map.of("aud", "client", "iss", "https://evil.example", "sub", "42", "email", "a@b.c",
                        "email_verified", "true"), "client"));
        assertThrows(ApiException.class, () -> GoogleTokenVerifier.check(
                Map.of("aud", "client", "iss", "accounts.google.com", "sub", "42", "email", "a@b.c",
                        "email_verified", "false"), "client"));
    }
}
