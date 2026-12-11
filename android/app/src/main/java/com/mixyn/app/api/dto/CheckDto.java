package com.mixyn.app.api.dto;

import androidx.annotation.Nullable;

import java.util.List;

/** The user's own OutfitCHECK, with who gave how many stars. */
public class CheckDto {
    public long id;
    public String takenOn;
    public String createdAt;
    public List<String> tags;
    public List<String> seasons;
    public int sentTo;
    public int stars;
    public List<Rating> ratings;
    /** null, PENDING, DONE, PARTIAL (a piece isn't in the wardrobe) or FAILED. */
    @Nullable
    public String recognition;
    /** The pieces of the wardrobe worn on the photo. */
    public List<ItemDto> pieces;

    public static class Rating {
        public PersonDto person;
        public int stars;
    }
}
