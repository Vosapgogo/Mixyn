package com.mixyn.check;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.mixyn.friend.FriendDtos.Person;
import com.mixyn.item.ItemDtos.ItemResponse;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class CheckDtos {

    private CheckDtos() {
    }

    /**
     * The user's own OutfitCHECK. Only here is it told who gave how many stars, and which pieces of the
     * wardrobe it shows ({@code recognition}: see V11).
     */
    public record OwnCheck(Long id, LocalDate takenOn, Instant createdAt, List<String> tags, List<String> seasons,
            String caption, long sentTo, int stars, List<Rating> ratings, String recognition, List<ItemResponse> pieces) {
    }

    /** The pieces the user says they wore; replaces what was there. */
    public record PiecesRequest(@NotNull @Size(max = 20) List<Long> itemIds) {
    }

    public record Rating(Person person, int stars) {
    }

    /**
     * A friend's OutfitCHECK as the one it was sent to sees it: their own stars (0: none yet) and whether
     * they may still give or change them. Nothing about anyone else's rating.
     */
    public record Received(Long id, Person from, Instant sentAt, List<String> tags, List<String> seasons,
            String caption, int myStars, boolean canRate) {
    }

    /** Null fields stay as they are. */
    public record Change(@Size(max = 8) List<String> tags, @Size(max = 5) List<String> seasons,
            @Size(max = 140) String caption) {
    }

    /** The friends to send to; a group is turned into its members by the app. */
    public record SendRequest(@NotEmpty @Size(max = 200) List<Long> friendIds) {
    }

    public record StarsRequest(@Min(1) @Max(5) int stars) {
    }

    /** A finished month: the best of the user and their friends, best first; either list may be empty. */
    public record Recap(String month, List<RecapPerson> people, List<RecapPhoto> photos) {
    }

    public record RecapPerson(Person person, boolean me, int stars) {
    }

    /** One of the month's most starred photos, among the user's own and those sent to them. */
    public record RecapPhoto(Long checkId, Person person, boolean me, int stars) {
    }
}
