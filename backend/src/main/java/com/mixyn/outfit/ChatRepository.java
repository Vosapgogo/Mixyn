package com.mixyn.outfit;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ChatRepository extends JpaRepository<Chat, Long> {

    List<Chat> findByUserIdOrderByUpdatedAtDesc(Long userId);
}
