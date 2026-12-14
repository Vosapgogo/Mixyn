package com.mixyn.outfit;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ChatFolderRepository extends JpaRepository<ChatFolder, Long> {

    List<ChatFolder> findByUserIdOrderByCreatedAt(Long userId);

    long countByUserId(Long userId);
}
