package com.mixyn.check;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One friend an OutfitCHECK was sent to. */
@Entity
@Table(name = "outfit_check_sends")
public class CheckSend {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "check_id", nullable = false)
    private Long checkId;

    @Column(name = "recipient_id", nullable = false)
    private Long recipientId;

    @Column(name = "sent_at", nullable = false)
    private Instant sentAt;

    protected CheckSend() {
    }

    CheckSend(Long checkId, Long recipientId, Instant sentAt) {
        this.checkId = checkId;
        this.recipientId = recipientId;
        this.sentAt = sentAt;
    }

    Long getCheckId() {
        return checkId;
    }

    Long getRecipientId() {
        return recipientId;
    }

    Instant getSentAt() {
        return sentAt;
    }
}
