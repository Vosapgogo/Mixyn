package com.mixyn.friend;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Two users: friends, or one of them (the requester) waiting for the other's answer. */
@Entity
@Table(name = "friendships")
public class Friendship {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** The pair is always stored smaller id first, so it can exist only once. */
    @Column(name = "user_low", nullable = false)
    private Long userLow;

    @Column(name = "user_high", nullable = false)
    private Long userHigh;

    @Column(name = "requester_id", nullable = false)
    private Long requesterId;

    @Column(nullable = false)
    private boolean accepted;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected Friendship() {
    }

    Friendship(Long requesterId, Long otherId, boolean accepted) {
        this.userLow = Math.min(requesterId, otherId);
        this.userHigh = Math.max(requesterId, otherId);
        this.requesterId = requesterId;
        this.accepted = accepted;
    }

    Long other(Long userId) {
        return userLow.equals(userId) ? userHigh : userLow;
    }

    Long getRequesterId() {
        return requesterId;
    }

    boolean isAccepted() {
        return accepted;
    }

    void accept() {
        accepted = true;
    }
}
