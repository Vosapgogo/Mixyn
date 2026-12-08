package com.mixyn.check;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface OutfitCheckRepository extends JpaRepository<OutfitCheck, Long> {

    List<OutfitCheck> findByUserIdAndTakenOnBetweenOrderByCreatedAt(Long userId, LocalDate from, LocalDate to);

    List<OutfitCheck> findByUserId(Long userId);

    long countByUserIdAndTakenOn(Long userId, LocalDate takenOn);
}
