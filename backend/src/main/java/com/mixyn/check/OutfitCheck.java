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

    /** A file in the private folder (PrivatePhotos), never among the open item pictures. */
    @Column(name = "image_file", nullable = false, length = 60)
    private String imageFile;

    private String tags;

    @Column(length = 30)
    private String season;

    @Column(length = 140)
    private String caption;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected OutfitCheck() {
    }

    OutfitCheck(Long userId, LocalDate takenOn, String imageFile, Instant createdAt) {
        this.userId = userId;
        this.takenOn = takenOn;
        this.imageFile = imageFile;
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

    String getImageFile() {
        return imageFile;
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
