package com.mixyn.check;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CheckRatingRepository extends JpaRepository<CheckRating, Long> {

    Optional<CheckRating> findByCheckIdAndRaterId(Long checkId, Long raterId);

    List<CheckRating> findByCheckIdOrderById(Long checkId);
}
