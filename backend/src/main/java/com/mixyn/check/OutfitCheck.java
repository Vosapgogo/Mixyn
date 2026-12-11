package com.mixyn.check;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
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

    /** See V11: null, PENDING, DONE, PARTIAL or FAILED. */
    @Column(length = 10)
    private String recognition;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "outfit_check_pieces", joinColumns = @JoinColumn(name = "check_id"))
    @Column(name = "item_id", nullable = false)
    private Set<Long> itemIds = new LinkedHashSet<>();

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

    String getRecognition() {
        return recognition;
    }

    void setRecognition(String recognition) {
        this.recognition = recognition;
    }

    Set<Long> getItemIds() {
        return itemIds;
    }

    void setItemIds(Collection<Long> ids) {
        itemIds.clear();
        itemIds.addAll(ids);
    }

    Instant getCreatedAt() {
        return createdAt;
    }
}
