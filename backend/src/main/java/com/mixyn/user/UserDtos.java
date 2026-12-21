package com.mixyn.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class UserDtos {

    private UserDtos() {
    }

    public record RegisterRequest(
            @NotBlank @Size(max = 50) String name,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 8, max = 72) String password,
            @NotBlank @Size(max = 80) String city,
            @Size(max = 80) String country,
            @NotNull Double latitude,
            @NotNull Double longitude,
            Boolean adult) {
        // Trim before validation: phone keyboards often add a trailing space.
        public RegisterRequest {
            name = trim(name);
            email = trim(email);
            city = trim(city);
            country = trim(country);
        }
    }

    public record LoginRequest(@NotBlank String email, @NotBlank String password) {
        public LoginRequest {
            email = trim(email);
        }
    }

    /** The user as the app sees them; avatarUrl is null without a profile photo. */
    public record UserResponse(Long id, String name, String email, String city, String country, Double latitude,
            Double longitude, String username, String avatarUrl, boolean hasPassword) {
        static UserResponse from(User user) {
            return new UserResponse(user.getId(), user.getName(), user.getEmail(), user.getCity(), user.getCountry(),
                    user.getLatitude(), user.getLongitude(), user.getUsername(),
                    user.getAvatarFile() == null ? null : "/images/" + user.getAvatarFile(),
                    user.getPasswordHash() != null);
        }
    }

    /** Body of PUT /api/me: the whole profile as the edit screen has it. The city comes from the suggestions. */
    public record ProfileUpdate(
            @NotBlank @Size(max = 50) String name,
            @Size(max = 31) String username,
            @NotBlank @Size(max = 80) String city,
            @Size(max = 80) String country,
            @NotNull Double latitude,
            @NotNull Double longitude) {
        public ProfileUpdate {
            name = trim(name);
            username = trim(username);
            city = trim(city);
        }
    }

    /** Body of PUT /api/me/password. */
    public record PasswordChange(@NotBlank String currentPassword, @NotBlank @Size(min = 8, max = 72) String newPassword) {
    }

    /**
     * Body of POST /api/auth/google: the token Google gave the app, then what the answer asked for. A new
     * person also sends the city and that they are 18 or older; someone whose email already has a Mixyn
     * account sends that account's password once, to connect the two.
     */
    public record GoogleRequest(@NotBlank String idToken, String password, String city, String country,
            Double latitude, Double longitude, Boolean adult) {
        public GoogleRequest {
            city = trim(city);
            country = trim(country);
        }
    }

    /** Body of POST /api/auth/password/code: who forgot their password. */
    public record CodeRequest(@NotBlank @Email @Size(max = 254) String email) {
        public CodeRequest {
            email = trim(email);
        }
    }

    /** Body of POST /api/auth/password/verify: the code from the email. */
    public record CodeCheck(@NotBlank @Email @Size(max = 254) String email, @NotBlank @Size(max = 6) String code) {
        public CodeCheck {
            email = trim(email);
            code = trim(code);
        }
    }

    /** Body of POST /api/auth/password/reset: the same code again, and the new password. */
    public record PasswordReset(@NotBlank @Email @Size(max = 254) String email, @NotBlank @Size(max = 6) String code,
            @NotBlank @Size(min = 8, max = 72) String newPassword) {
        public PasswordReset {
            email = trim(email);
            code = trim(code);
        }
    }

    public record AuthResponse(UserResponse user, String token) {
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }
}
