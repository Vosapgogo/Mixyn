package com.mixyn.check;

import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CheckSendRepository extends JpaRepository<CheckSend, Long> {

    boolean existsByCheckIdAndRecipientId(Long checkId, Long recipientId);

    long countByCheckId(Long checkId);

    /** What was sent to the user since a moment, newest first. */
    List<CheckSend> findByRecipientIdAndSentAtAfterOrderBySentAtDesc(Long recipientId, Instant since);
}
