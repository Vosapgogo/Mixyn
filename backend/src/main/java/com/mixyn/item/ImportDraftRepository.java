package com.mixyn.item;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ImportDraftRepository extends JpaRepository<ImportDraft, Long> {

    List<ImportDraft> findByImportIdOrderById(Long importId);
}
