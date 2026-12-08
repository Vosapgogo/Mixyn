package com.mixyn.friend;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface FriendshipRepository extends JpaRepository<Friendship, Long> {

    Optional<Friendship> findByUserLowAndUserHigh(Long userLow, Long userHigh);

    /** Every row the user is in, friends and requests either way, oldest first. */
    @Query("select f from Friendship f where f.userLow = ?1 or f.userHigh = ?1 order by f.createdAt")
    List<Friendship> findAllOf(Long userId);
}
