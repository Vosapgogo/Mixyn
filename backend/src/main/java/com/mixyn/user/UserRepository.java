package com.mixyn.user;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    Optional<User> findByGoogleSub(String googleSub);

    boolean existsByEmail(String email);

    Optional<User> findByFriendCode(String friendCode);

    /** Whether someone else already has this username. */
    boolean existsByUsernameAndIdNot(String username, Long id);
}
