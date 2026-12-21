package com.mixyn.user;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.mixyn.user.UserDtos.AuthResponse;
import com.mixyn.user.UserDtos.CodeCheck;
import com.mixyn.user.UserDtos.CodeRequest;
import com.mixyn.user.UserDtos.PasswordReset;
import com.mixyn.user.UserDtos.GoogleRequest;
import com.mixyn.user.UserDtos.LoginRequest;
import com.mixyn.user.UserDtos.RegisterRequest;
import com.mixyn.user.UserDtos.UserResponse;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

@RestController
public class AuthController {

    private final AuthService authService;

    private final AttemptLimiter limiter;

    private final GoogleAuthService googleAuth;

    private final PasswordResetService resets;

    public AuthController(AuthService authService, GoogleAuthService googleAuth, PasswordResetService resets,
            AttemptLimiter limiter) {
        this.resets = resets;
        this.authService = authService;
        this.googleAuth = googleAuth;
        this.limiter = limiter;
    }

    @PostMapping("/api/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest request, HttpServletRequest http) {
        return limiter.signUp(http.getRemoteAddr(), () -> authService.register(request));
    }

    @PostMapping("/api/auth/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        return limiter.guard(http.getRemoteAddr(), request.email(),
                () -> authService.login(request.email(), request.password()));
    }

    /** Sign in or sign up with the token Google gave the app; see {@link GoogleAuthService}. */
    @PostMapping("/api/auth/google")
    public AuthResponse google(@Valid @RequestBody GoogleRequest request, HttpServletRequest http) {
        return googleAuth.signIn(request, http.getRemoteAddr());
    }

    /** Mails a code to whoever forgot their password; the answer is the same for an unknown email. */
    @PostMapping("/api/auth/password/code")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void passwordCode(@Valid @RequestBody CodeRequest request, HttpServletRequest http) {
        resets.sendCode(request.email(), http.getRemoteAddr());
    }

    @PostMapping("/api/auth/password/verify")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void verifyCode(@Valid @RequestBody CodeCheck request, HttpServletRequest http) {
        limiter.guard(http.getRemoteAddr(), request.email(), () -> {
            resets.verify(request.email(), request.code());
            return null;
        });
    }

    @PostMapping("/api/auth/password/reset")
    public AuthResponse resetPassword(@Valid @RequestBody PasswordReset request, HttpServletRequest http) {
        return limiter.guard(http.getRemoteAddr(), request.email(),
                () -> resets.reset(request.email(), request.code(), request.newPassword()));
    }

    @PostMapping("/api/auth/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@RequestAttribute(AuthInterceptor.TOKEN) String token) {
        authService.logout(token);
    }

    @GetMapping("/api/me")
    public UserResponse me(@RequestAttribute(AuthInterceptor.USER_ID) Long userId) {
        return authService.getUser(userId);
    }
}
