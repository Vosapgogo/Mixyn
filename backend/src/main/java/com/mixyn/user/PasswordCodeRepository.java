package com.mixyn.user;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface PasswordCodeRepository extends JpaRepository<PasswordCode, Long> {

    /**
     * Counts a try before the code is compared, in one statement, so tries sent at once can't get past the
     * limit. Returns 0 when there is no code or its tries are used up.
     */
    @Modifying
    @Query("update PasswordCode c set c.attempts = c.attempts + 1 where c.userId = ?1 and c.attempts < ?2")
    int takeTry(Long userId, int limit);
}
