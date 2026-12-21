package com.mixyn.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import com.mixyn.common.ApiException;

/** The mailed code: who gets one, what it opens and when it stops working. No Spring, no database, no mail. */
class PasswordResetServiceTest {

    private final UserRepository users = mock(UserRepository.class);
    private final PasswordCodeRepository codes = mock(PasswordCodeRepository.class);
    private final SessionRepository sessions = mock(SessionRepository.class);
    private final Mailer mailer = mock(Mailer.class);
    private final PasswordResetService resets = new PasswordResetService(users, codes, sessions,
            new AuthService(users, sessions), mailer, new AttemptLimiter());

    private final User user = new User("Koko", "koko@example.com", null, "Kyiv", "Ukraine", 50.45, 30.52);

    @BeforeEach
    void setUp() {
        when(mailer.enabled()).thenReturn(true);
        when(users.findByEmail("koko@example.com")).thenReturn(Optional.of(user));
    }

    private void mailed(String code, Instant until) {
        when(codes.takeTry(any(), eq(PasswordResetService.TRIES))).thenReturn(1);
        when(codes.findById(any())).thenReturn(
                Optional.of(new PasswordCode(user.getId(), new BCryptPasswordEncoder().encode(code), until)));
    }

    @Test
    void anUnknownEmailGetsNoMailAndNoError() {
        resets.sendCode("nobody@example.com", "1.2.3.4");

        verify(mailer, never()).send(anyString(), anyString(), anyString());
    }

    @Test
    void theMailedCodeIsSavedOnlyAsAHash() {
        resets.sendCode("Koko@example.com", "1.2.3.4");

        ArgumentCaptor<String> subject = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<PasswordCode> saved = ArgumentCaptor.forClass(PasswordCode.class);
        verify(mailer).send(eq("koko@example.com"), subject.capture(), anyString());
        verify(codes).save(saved.capture());
        String code = subject.getValue().replaceAll("\\D", "");
        assertEquals(6, code.length());
        assertEquals(true, new BCryptPasswordEncoder().matches(code, saved.getValue().getCodeHash()));
    }

    @Test
    void onlyThreeCodesAnHour() {
        for (int i = 0; i < AttemptLimiter.CODES_PER_EMAIL; i++) {
            resets.sendCode("koko@example.com", "1.2.3.4");
        }

        ApiException refused = assertThrows(ApiException.class,
                () -> resets.sendCode("koko@example.com", "5.6.7.8"));
        assertEquals("too_many_attempts", refused.getCode());
    }

    @Test
    void aWrongOrOldCodeChangesNothing() {
        mailed("123456", Instant.now().plusSeconds(60));
        assertEquals("wrong_code", assertThrows(ApiException.class,
                () -> resets.reset("koko@example.com", "654321", "new-password")).getCode());

        mailed("123456", Instant.now().minusSeconds(1));
        assertEquals("wrong_code", assertThrows(ApiException.class,
                () -> resets.verify("koko@example.com", "123456")).getCode());

        verify(users, never()).save(any());
    }

    @Test
    void theRightCodeSetsThePasswordAndSignsOutTheOtherPhones() {
        mailed("123456", Instant.now().plusSeconds(60));

        resets.reset("koko@example.com", "123456", "new-password");

        assertEquals(true, new BCryptPasswordEncoder().matches("new-password", user.getPasswordHash()));
        verify(codes).deleteById(user.getId());
        verify(sessions).deleteByUserId(user.getId());
    }
}
