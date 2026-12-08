package com.mixyn.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.mixyn.common.ApiException;
import com.mixyn.user.UserDtos.RegisterRequest;

/** What protects a server reachable from the internet. */
class ProtectionTest {

    private final UserRepository users = mock(UserRepository.class);
    private final SessionRepository sessions = mock(SessionRepository.class);
    private final AuthService auth = new AuthService(users, sessions);
    private final AtomicLong now = new AtomicLong(1_000_000);
    private final AttemptLimiter limiter = new AttemptLimiter(now::get);

    @Test
    void signUpNeedsAnAdult() {
        assertEquals("validation_failed", refusal(() -> auth.register(request(false))));
        verify(users, never()).save(any());

        when(users.save(any())).thenAnswer(call -> call.getArgument(0));
        auth.register(request(true));
        verify(users).save(any());
    }

    @Test
    void oneAddressGetsOnlyAFewNewAccountsADay() {
        for (int i = 0; i < AttemptLimiter.NEW_ACCOUNTS; i++) {
            assertEquals("made", limiter.signUp("1.2.3.4", () -> "made"));
        }
        assertEquals("too_many_attempts", refusal(() -> limiter.signUp("1.2.3.4", () -> "made")));
        assertEquals("made", limiter.signUp("5.6.7.8", () -> "made"));

        now.addAndGet(AttemptLimiter.DAY_MS);
        assertEquals("made", limiter.signUp("1.2.3.4", () -> "made"));
    }

    @Test
    void aRefusedSignUpDoesNotUseUpTheDaysAccounts() {
        for (int i = 0; i < AttemptLimiter.NEW_ACCOUNTS; i++) {
            refusal(() -> limiter.signUp("1.2.3.4", () -> {
                throw new ApiException(HttpStatus.CONFLICT, "email_taken", "no");
            }));
        }
        assertEquals("made", limiter.signUp("1.2.3.4", () -> "made"));
    }

    @Test
    void aFewWrongPasswordsCloseTheDoorForAQuarterOfAnHour() {
        for (int i = 0; i < AttemptLimiter.PER_ACCOUNT; i++) {
            assertEquals("invalid_credentials", refusal(() -> wrong("1.2.3.4", "Koko@example.com")));
        }
        assertEquals("too_many_attempts", refusal(() -> limiter.guard("1.2.3.4", "koko@example.com", () -> "in")));
        // Someone else's address is not shut out by that.
        assertEquals("in", limiter.guard("5.6.7.8", "koko@example.com", () -> "in"));

        now.addAndGet(AttemptLimiter.WINDOW_MS);
        assertEquals("in", limiter.guard("1.2.3.4", "koko@example.com", () -> "in"));
    }

    @Test
    void oneAddressCannotTryAccountAfterAccount() {
        for (int i = 0; i < AttemptLimiter.PER_ADDRESS; i++) {
            String email = "friend" + i + "@example.com";
            refusal(() -> wrong("1.2.3.4", email));
        }
        assertEquals("too_many_attempts", refusal(() -> limiter.guard("1.2.3.4", null, () -> "in")));
    }

    @Test
    void rightPasswordsAreNeverCounted() {
        for (int i = 0; i < 100; i++) {
            assertEquals("in", limiter.guard("1.2.3.4", "koko@example.com", () -> "in"));
        }
    }

    @Test
    void aSessionLeftForMonthsStopsWorking() {
        Session fresh = new Session("fresh", 1L);
        Session old = new Session("old", 1L);
        old.used(Instant.now().minus(AuthService.SESSION_IDLE).minus(Duration.ofDays(1)));
        when(sessions.findById("fresh")).thenReturn(Optional.of(fresh));
        when(sessions.findById("old")).thenReturn(Optional.of(old));

        assertTrue(auth.userIdForToken("fresh").isPresent());
        assertFalse(auth.userIdForToken("old").isPresent());
        verify(sessions).delete(old);
    }

    private Object wrong(String address, String email) {
        return limiter.guard(address, email, () -> {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "invalid_credentials", "no");
        });
    }

    private static String refusal(org.junit.jupiter.api.function.Executable call) {
        return assertThrows(ApiException.class, call).getCode();
    }

    private static RegisterRequest request(boolean adult) {
        return new RegisterRequest("Friend", "friend@example.com", "password123", "Kyiv", "Ukraine",
                50.45, 30.52, adult);
    }
}
