package com.mixyn.user;

import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mixyn.common.ApiException;
import com.mixyn.user.GoogleVerifier.Identity;
import com.mixyn.user.UserDtos.AuthResponse;
import com.mixyn.user.UserDtos.GoogleRequest;
import com.mixyn.user.UserDtos.UserResponse;

/**
 * Sign-in and sign-up with Google. Someone Google has seen before just gets in. A new email needs a city and
 * the 18+ confirmation, so the answer {@code google_needs_details} (409) asks the app for them. An email that
 * already has a Mixyn account is connected to Google only once the account's password is given:
 * {@code google_needs_password} (409), so nobody can take over an account just by owning a matching address.
 */
@Service
public class GoogleAuthService {

    private final GoogleVerifier google;
    private final UserRepository users;
    private final AuthService auth;
    private final AttemptLimiter limiter;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public GoogleAuthService(GoogleVerifier google, UserRepository users, AuthService auth, AttemptLimiter limiter) {
        this.google = google;
        this.users = users;
        this.auth = auth;
        this.limiter = limiter;
    }

    @Transactional
    public AuthResponse signIn(GoogleRequest request, String address) {
        Identity who = google.verify(request.idToken());
        User known = users.findByGoogleSub(who.sub()).orElse(null);
        if (known != null) {
            return respond(known);
        }
        User sameEmail = users.findByEmail(who.email()).orElse(null);
        if (sameEmail != null) {
            return connect(sameEmail, who, request, address);
        }
        return create(who, request, address);
    }

    private AuthResponse connect(User user, Identity who, GoogleRequest request, String address) {
        String password = request.password();
        if (password == null || password.isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "google_needs_password",
                    "An account with this email already exists. Enter its password once to connect Google.");
        }
        // Wrong passwords count against the account, like at the log-in.
        return limiter.guard(address, who.email(), () -> {
            boolean right = user.getPasswordHash() != null && !AuthService.tooLong(password)
                    && passwordEncoder.matches(password, user.getPasswordHash());
            if (!right) {
                throw new ApiException(HttpStatus.UNAUTHORIZED, "invalid_credentials", "Email or password is incorrect");
            }
            user.setGoogleSub(who.sub());
            return respond(users.save(user));
        });
    }

    private AuthResponse create(Identity who, GoogleRequest request, String address) {
        boolean details = request.city() != null && !request.city().isEmpty()
                && request.latitude() != null && request.longitude() != null;
        if (!details || request.adult() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "google_needs_details",
                    "Tell us your city and confirm you are 18 or older.");
        }
        if (!request.adult()) { // the free AI's terms
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", "Mixyn is for people 18 or older");
        }
        return limiter.signUp(address, () -> {
            String name = who.name().length() > 50 ? who.name().substring(0, 50) : who.name();
            User user = new User(name, who.email().toLowerCase(Locale.ROOT), null, request.city(), request.country(),
                    request.latitude(), request.longitude());
            user.setGoogleSub(who.sub());
            return respond(users.save(user));
        });
    }

    private AuthResponse respond(User user) {
        return new AuthResponse(UserResponse.from(user), auth.createSession(user));
    }
}
