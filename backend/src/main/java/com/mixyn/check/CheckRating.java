package com.mixyn.check;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One person's stars for one OutfitCHECK. */
@Entity
@Table(name = "outfit_check_ratings")
public class CheckRating {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "check_id", nullable = false)
    private Long checkId;

    @Column(name = "rater_id", nullable = false)
    private Long raterId;

    @Column(nullable = false)
    private int stars;

    /** Whether the one allowed change has been used. */
    @Column(nullable = false)
    private boolean changed;

    protected CheckRating() {
    }

    CheckRating(Long checkId, Long raterId, int stars) {
        this.checkId = checkId;
        this.raterId = raterId;
        this.stars = stars;
    }

    Long getCheckId() {
        return checkId;
    }

    Long getRaterId() {
        return raterId;
    }

    int getStars() {
        return stars;
    }

    boolean isChanged() {
        return changed;
    }

    void change(int newStars) {
        stars = newStars;
        changed = true;
    }
}
