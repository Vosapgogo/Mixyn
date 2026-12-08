package com.mixyn.item;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import jakarta.persistence.LockModeType;

public interface ImportJobRepository extends JpaRepository<ImportJob, Long> {

    List<ImportJob> findByUserId(Long userId);

    /** Locks the import until the transaction ends, so the worker and the user can't change it at once. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ImportJob> findLockedById(Long id);
}
