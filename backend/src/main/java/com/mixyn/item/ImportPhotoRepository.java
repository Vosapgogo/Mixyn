package com.mixyn.item;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ImportPhotoRepository extends JpaRepository<ImportPhoto, Long> {

    long countByImportId(Long importId);

    long countByImportIdAndStatus(Long importId, ImportPhoto.Status status);

    List<ImportPhoto> findByImportIdAndStatusOrderById(Long importId, ImportPhoto.Status status);

    @Query("select p.id from ImportPhoto p where p.status = com.mixyn.item.ImportPhoto.Status.QUEUED order by p.id")
    List<Long> queuedIds();

    void deleteByImportId(Long importId);
}
