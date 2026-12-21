package com.mixyn.user;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mixyn.common.ApiException;
import com.mixyn.user.UserDtos.AuthResponse;
import com.mixyn.user.UserDtos.UserResponse;

/**
 * "Forgot password?": a 6-digit code is mailed to the account's email, and whoever types it back may set a
 * new password. A code lasts 15 minutes, takes a few tries and works once. Nothing tells whether an email
 * has an account: asking for a code always answers the same, and a wrong email looks like a wrong code.
 */
@Service
public class PasswordResetService {

    static final Duration LIFETIME = Duration.ofMinutes(15);
    /** Tries for one code, counting the check on the code screen and the one when the password is saved. */
    static final int TRIES = 6;

    private final UserRepository users;
    private final PasswordCodeRepository codes;
    private final SessionRepository sessions;
    private final AuthService auth;
    private final Mailer mailer;
    private final AttemptLimiter limiter;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private final SecureRandom random = new SecureRandom();

    public PasswordResetService(UserRepository users, PasswordCodeRepository codes, SessionRepository sessions,
            AuthService auth, Mailer mailer, AttemptLimiter limiter) {
        this.users = users;
        this.codes = codes;
        this.sessions = sessions;
        this.auth = auth;
        this.mailer = mailer;
        this.limiter = limiter;
    }

    @Transactional
    public void sendCode(String email, String address) {
        if (!mailer.enabled()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "mail_unavailable",
                    "Password recovery isn't set up on this server");
        }
        limiter.code(address, email);
        users.findByEmail(email.toLowerCase(Locale.ROOT)).ifPresent(user -> {
            String code = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
            codes.save(new PasswordCode(user.getId(), passwordEncoder.encode(code), Instant.now().plus(LIFETIME)));
            mailer.send(user.getEmail(), "Your Mixyn code: " + code,
                    "Hi " + user.getName() + ",\n\nYour code to set a new password is " + code
                            + ". It works for " + LIFETIME.toMinutes() + " minutes.\n\n"
                            + "If you didn't ask for it, ignore this email: your password stays as it is.\n");
        });
    }

    /** A wrong try must stay counted although it is answered with an error. */
    @Transactional(noRollbackFor = ApiException.class)
    public void verify(String email, String code) {
        check(email, code);
    }

    /** Sets the new password, signs out every phone and signs this one in. */
    @Transactional(noRollbackFor = ApiException.class)
    public AuthResponse reset(String email, String code, String newPassword) {
        if (AuthService.tooLong(newPassword)) {
            throw AuthService.passwordTooLong();
        }
        User user = check(email, code);
        codes.deleteById(user.getId());
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        users.save(user);
        sessions.deleteByUserId(user.getId());
        return new AuthResponse(UserResponse.from(user), auth.createSession(user));
    }

    private User check(String email, String code) {
        User user = users.findByEmail(email.toLowerCase(Locale.ROOT)).orElse(null);
        boolean right = user != null && codes.takeTry(user.getId(), TRIES) == 1
                && codes.findById(user.getId())
                        .filter(c -> c.getExpiresAt().isAfter(Instant.now()))
                        .filter(c -> passwordEncoder.matches(code, c.getCodeHash()))
                        .isPresent();
        if (!right) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "wrong_code",
                    "That code is wrong or has expired. Check the email or send a new one.");
        }
        return user;
    }
}
