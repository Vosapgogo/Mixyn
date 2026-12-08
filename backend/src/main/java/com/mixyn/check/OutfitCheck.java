package com.mixyn.check;

import java.time.Instant;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A photo of what the user wore on a day. */
@Entity
@Table(name = "outfit_checks")
public class OutfitCheck {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "taken_on", nullable = false)
    private LocalDate takenOn;

    // Both are files in the private folder (PrivatePhotos), never among the open item pictures.

    /** The photo as taken, background and all: what friends see. */
    @Column(name = "photo_file", nullable = false, length = 60)
    private String photoFile;

    /** The person cut out of it: what the author's calendar shows. */
    @Column(name = "image_file", nullable = false, length = 60)
    private String cutoutFile;

    private String tags;

    @Column(length = 30)
    private String season;

    @Column(length = 140)
    private String caption;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected OutfitCheck() {
    }

    OutfitCheck(Long userId, LocalDate takenOn, String photoFile, String cutoutFile, Instant createdAt) {
        this.userId = userId;
        this.takenOn = takenOn;
        this.photoFile = photoFile;
        this.cutoutFile = cutoutFile;
        this.createdAt = createdAt;
    }

    Long getId() {
        return id;
    }

    Long getUserId() {
        return userId;
    }

    LocalDate getTakenOn() {
        return takenOn;
    }

    String getPhotoFile() {
        return photoFile;
    }

    String getCutoutFile() {
        return cutoutFile;
    }

    String getTags() {
        return tags;
    }

    void setTags(String tags) {
        this.tags = tags;
    }

    String getSeason() {
        return season;
    }

    void setSeason(String season) {
        this.season = season;
    }

    String getCaption() {
        return caption;
    }

    void setCaption(String caption) {
        this.caption = caption;
    }

    Instant getCreatedAt() {
        return createdAt;
    }
}
