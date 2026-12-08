package com.mixyn.user;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A logged-in device: the app sends this token as "Authorization: Bearer <token>". */
@Entity
@Table(name = "sessions")
public class Session {

    @Id
    @Column(length = 64)
    private String token;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    /** When the app last used the token, to the day. */
    @Column(name = "last_used_at", nullable = false)
    private Instant lastUsedAt = Instant.now();

    protected Session() {
    }

    public Session(String token, Long userId) {
        this.token = token;
        this.userId = userId;
    }

    public String getToken() {
        return token;
    }

    public Long getUserId() {
        return userId;
    }

    public Instant getLastUsedAt() {
        return lastUsedAt;
    }

    public void used(Instant when) {
        this.lastUsedAt = when;
    }
}
