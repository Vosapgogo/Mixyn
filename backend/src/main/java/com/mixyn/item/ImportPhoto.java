package com.mixyn.item;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** An uploaded photo of an import: first waiting in the queue, then done or failed. */
@Entity
@Table(name = "import_photos")
public class ImportPhoto {

    public enum Status {
        QUEUED, DONE, FAILED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "import_id", nullable = false)
    private Long importId;

    /** Kept in the database, not among the public images, and only until it has been processed. */
    private byte[] data;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Status status = Status.QUEUED;

    /** Why nothing came out of a failed photo, in words for the user. */
    @Column(name = "error_message")
    private String errorMessage;

    protected ImportPhoto() {
    }

    public ImportPhoto(Long importId, byte[] data) {
        this.importId = importId;
        this.data = data;
    }

    public void done() {
        status = Status.DONE;
        data = null;
    }

    public void failed(String message) {
        status = Status.FAILED;
        errorMessage = message;
        data = null;
    }

    public Long getId() {
        return id;
    }

    public Long getImportId() {
        return importId;
    }

    public byte[] getData() {
        return data;
    }

    public Status getStatus() {
        return status;
    }

    public String getErrorMessage() {
        return errorMessage;
    }
}
