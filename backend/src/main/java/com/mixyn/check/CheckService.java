package com.mixyn.check;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mixyn.ai.CutoutService;
import com.mixyn.ai.PieceMatcher;
import com.mixyn.ai.PieceMatcher.Candidate;
import com.mixyn.ai.PieceMatcher.Match;
import com.mixyn.check.CheckDtos.OwnCheck;
import com.mixyn.check.CheckDtos.Rating;
import com.mixyn.check.CheckDtos.Received;
import com.mixyn.common.ApiException;
import com.mixyn.friend.FriendDtos.Person;
import com.mixyn.friend.FriendService;
import com.mixyn.item.Item;
import com.mixyn.item.ItemDtos.ItemResponse;
import com.mixyn.item.ItemRepository;
import com.mixyn.item.Labels;
import com.mixyn.storage.ImageStorage;
import com.mixyn.user.UserRepository;

/**
 * OutfitCHECK. Who sees one: its author, and a friend it was sent to for as long as the two are friends.
 * Everyone else is told there is no such photo. Friends see the photo as taken; the cut-out of the person
 * is for the author's calendar alone. The cutting is done by our own rembg. The AI service gets only the
 * separate copy the phone sends for recognizing the clothes, with the face already covered.
 */
@Service
public class CheckService {

    private static final Logger log = LoggerFactory.getLogger(CheckService.class);
    static final int MAX_PER_DAY = 20;
    static final int PHOTO_MAX_SIDE = 1600;
    /** How long a sent photo stays on the Today tab. */
    static final Duration FEED = Duration.ofHours(24);
    /** The AI is shown at most this many pieces, the newest first. */
    private static final int MAX_CANDIDATES = 150;
    private static final int CANDIDATE_SIDE = 256;
    /** The month closes, and its ratings freeze, by this clock. */
    private static final ZoneId ZONE = ZoneId.of("Europe/Kyiv");

    private final OutfitCheckRepository checks;
    private final CheckSendRepository sends;
    private final CheckRatingRepository ratings;
    private final PrivatePhotos photos;
    private final CutoutService cutouts;
    private final ImageStorage images;
    private final FriendService friends;
    private final UserRepository users;
    private final ItemRepository items;
    private final PieceMatcher matcher;
    private final Executor recognizing;
    private final Clock clock;

    @Autowired
    public CheckService(OutfitCheckRepository checks, CheckSendRepository sends, CheckRatingRepository ratings,
            PrivatePhotos photos, CutoutService cutouts, ImageStorage images, FriendService friends,
            UserRepository users, ItemRepository items, PieceMatcher matcher) {
        this(checks, sends, ratings, photos, cutouts, images, friends, users, items, matcher,
                Executors.newFixedThreadPool(2, task -> {
                    Thread thread = new Thread(task, "recognize");
                    thread.setDaemon(true);
                    return thread;
                }), Clock.system(ZONE));
    }

    CheckService(OutfitCheckRepository checks, CheckSendRepository sends, CheckRatingRepository ratings,
            PrivatePhotos photos, CutoutService cutouts, ImageStorage images, FriendService friends,
            UserRepository users, ItemRepository items, PieceMatcher matcher, Executor recognizing, Clock clock) {
        this.checks = checks;
        this.sends = sends;
        this.ratings = ratings;
        this.photos = photos;
        this.cutouts = cutouts;
        this.images = images;
        this.friends = friends;
        this.users = users;
        this.items = items;
        this.matcher = matcher;
        this.recognizing = recognizing;
        this.clock = clock;
    }

    /**
     * A new photo: it is kept as it is, for friends, and the person cut out of it, for the calendar.
     *
     * @param date the phone's own today; a date further off than a time zone can explain is not believed
     */
    public OwnCheck create(Long userId, byte[] photo, LocalDate date) {
        LocalDate today = LocalDate.now(clock);
        LocalDate takenOn = date == null || date.isBefore(today.minusDays(1)) || date.isAfter(today.plusDays(1))
                ? today : date;
        if (checks.countByUserIdAndTakenOn(userId, takenOn) >= MAX_PER_DAY) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "too_many_checks", "That's enough photos for today");
        }
        // Not in a transaction: cutting takes seconds, and no database connection should wait for it.
        byte[] kept = images.asJpeg(photo, PHOTO_MAX_SIDE);
        byte[] cutout = cutOut(kept);
        return own(checks.save(new OutfitCheck(userId, takenOn, photos.save(kept, "jpg"),
                photos.save(cutout, "png"), clock.instant())));
    }

    private byte[] cutOut(byte[] photo) {
        byte[] person = cutouts.person(photo, "check.jpg");
        try {
            return images.cropToItem(person);
        } catch (ApiException nobody) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "no_person",
                    "We couldn't see you in this photo. Step back so all of you is in the frame.");
        }
    }

    /**
     * Starts looking for the user's own pieces on a photo; the answer is on the check later.
     *
     * @param covered the photo again, as the phone prepared it for the AI: with the face covered
     */
    public OwnCheck recognize(Long userId, Long checkId, byte[] covered) {
        OutfitCheck check = mine(userId, checkId);
        byte[] photo = images.asJpeg(covered, PHOTO_MAX_SIDE);
        check.setRecognition("PENDING");
        OwnCheck pending = own(checks.save(check));
        recognizing.execute(() -> findPieces(userId, checkId, photo));
        return pending;
    }

    private void findPieces(Long userId, Long checkId, byte[] photo) {
        Optional<Match> match = Optional.empty();
        try {
            List<Candidate> wardrobe = items.findByUserIdOrderByCreatedAtDesc(userId).stream()
                    .limit(MAX_CANDIDATES)
                    .map(item -> new Candidate(item.getId(),
                            item.getType() == null ? "unknown kind" : item.getType().getLabel(),
                            images.thumbnail(item.getImageFile(), CANDIDATE_SIDE)))
                    .toList();
            match = wardrobe.isEmpty() ? Optional.of(new Match(Set.of(), true))
                    : matcher.match(userId, photo, wardrobe);
        } catch (RuntimeException e) {
            log.warn("Could not recognize the pieces of check {}: {}", checkId, e.toString());
        }
        OutfitCheck check = checks.findById(checkId).orElse(null);
        // Gone meanwhile, or the user has already ticked the pieces themselves.
        if (check == null || !"PENDING".equals(check.getRecognition())) {
            return;
        }
        match.ifPresent(found -> check.setItemIds(found.itemIds()));
        check.setRecognition(match.map(found -> found.unmatched() || found.itemIds().isEmpty() ? "PARTIAL" : "DONE")
                .orElse("FAILED"));
        checks.save(check);
    }

    /** The pieces as the user ticked them. */
    @Transactional
    public OwnCheck setPieces(Long userId, Long checkId, List<Long> itemIds) {
        OutfitCheck check = mine(userId, checkId);
        Set<Long> wardrobe = items.findByUserIdOrderByCreatedAtDesc(userId).stream().map(Item::getId)
                .collect(Collectors.toSet());
        if (!wardrobe.containsAll(itemIds)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "not_yours", "That piece isn't in your wardrobe");
        }
        check.setItemIds(new LinkedHashSet<>(itemIds));
        check.setRecognition("DONE");
        return own(check);
    }

    @Transactional(readOnly = true)
    public List<OwnCheck> list(Long userId, LocalDate from, LocalDate to) {
        return checks.findByUserIdAndTakenOnBetweenOrderByCreatedAt(userId, from, to).stream()
                .map(this::own).toList();
    }

    @Transactional(readOnly = true)
    public OwnCheck get(Long userId, Long checkId) {
        return own(mine(userId, checkId));
    }

    @Transactional
    public OwnCheck change(Long userId, Long checkId, List<String> tags, List<String> seasons, String caption) {
        OutfitCheck check = mine(userId, checkId);
        if (tags != null) {
            check.setTags(Labels.joinTags(tags));
        }
        if (seasons != null) {
            check.setSeason(Labels.joinSeasons(seasons));
        }
        if (caption != null) {
            check.setCaption(caption.isBlank() ? null : caption.trim());
        }
        return own(check);
    }

    /** The photo, its sends and its ratings are gone. */
    @Transactional
    public void delete(Long userId, Long checkId) {
        OutfitCheck check = mine(userId, checkId);
        checks.delete(check); // the database takes the sends and ratings along
        deleteFiles(check);
    }

    /** For deleting an account. */
    @Transactional
    public void deleteAll(Long userId) {
        for (OutfitCheck check : checks.findByUserId(userId)) {
            checks.delete(check);
            deleteFiles(check);
        }
    }

    @Transactional
    public OwnCheck send(Long userId, Long checkId, List<Long> friendIds) {
        OutfitCheck check = mine(userId, checkId);
        Set<Long> recipients = new LinkedHashSet<>(friendIds);
        if (!friends.friendIds(userId).containsAll(recipients)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "not_friends", "You can only send to friends");
        }
        for (Long recipient : recipients) {
            if (!sends.existsByCheckIdAndRecipientId(checkId, recipient)) {
                sends.save(new CheckSend(checkId, recipient, clock.instant()));
            }
        }
        return own(check);
    }

    /** What friends sent in the last day, newest first. */
    @Transactional(readOnly = true)
    public List<Received> received(Long userId) {
        Set<Long> myFriends = friends.friendIds(userId);
        return sends.findByRecipientIdAndSentAtAfterOrderBySentAtDesc(userId, clock.instant().minus(FEED)).stream()
                .map(send -> checks.findById(send.getCheckId())
                        .filter(check -> myFriends.contains(check.getUserId()))
                        .map(check -> received(userId, check, send.getSentAt()))
                        .orElse(null))
                .filter(Objects::nonNull)
                .toList();
    }

    /** 1 to 5 stars for a friend's photo: once, and one change of mind. */
    @Transactional
    public Received rate(Long userId, Long checkId, int stars) {
        OutfitCheck check = visible(userId, checkId);
        if (check.getUserId().equals(userId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "own_photo", "You can't rate your own photo");
        }
        if (closed(check)) {
            throw new ApiException(HttpStatus.CONFLICT, "month_closed", "That month is closed");
        }
        CheckRating rating = ratings.findByCheckIdAndRaterId(checkId, userId).orElse(null);
        if (rating == null) {
            ratings.save(new CheckRating(checkId, userId, stars));
        } else if (rating.getStars() != stars) {
            if (rating.isChanged()) {
                throw new ApiException(HttpStatus.CONFLICT, "already_changed", "You have already changed this rating");
            }
            rating.change(stars);
        }
        return received(userId, check, check.getCreatedAt());
    }

    /** The photo with its background, for whoever may see this OutfitCHECK. */
    @Transactional(readOnly = true)
    public byte[] photo(Long userId, Long checkId) {
        return photos.read(visible(userId, checkId).getPhotoFile());
    }

    /** The cut-out, for the author's calendar. */
    @Transactional(readOnly = true)
    public byte[] cutout(Long userId, Long checkId) {
        return photos.read(mine(userId, checkId).getCutoutFile());
    }

    private void deleteFiles(OutfitCheck check) {
        photos.delete(check.getPhotoFile());
        photos.delete(check.getCutoutFile());
    }

    private OutfitCheck visible(Long userId, Long checkId) {
        return checks.findById(checkId)
                .filter(check -> check.getUserId().equals(userId)
                        || sends.existsByCheckIdAndRecipientId(checkId, userId)
                                && friends.friendIds(userId).contains(check.getUserId()))
                .orElseThrow(CheckService::missing);
    }

    private OutfitCheck mine(Long userId, Long checkId) {
        return checks.findById(checkId).filter(check -> check.getUserId().equals(userId))
                .orElseThrow(CheckService::missing);
    }

    private static ApiException missing() {
        return new ApiException(HttpStatus.NOT_FOUND, "not_found", "There is no such photo");
    }

    private boolean closed(OutfitCheck check) {
        return YearMonth.from(check.getTakenOn()).isBefore(YearMonth.now(clock));
    }

    private OwnCheck own(OutfitCheck check) {
        List<Rating> given = ratings.findByCheckIdOrderById(check.getId()).stream()
                .map(rating -> users.findById(rating.getRaterId())
                        .map(rater -> new Rating(Person.from(rater), rating.getStars()))
                        .orElse(null))
                .filter(Objects::nonNull)
                .toList();
        List<ItemResponse> pieces = check.getItemIds().isEmpty() ? List.of()
                : items.findAllById(check.getItemIds()).stream()
                        .sorted(Comparator.comparing((Item item) -> item.getCategory() == null
                                ? Integer.MAX_VALUE : item.getCategory().ordinal()).thenComparing(Item::getId))
                        .map(ItemResponse::from).toList();
        return new OwnCheck(check.getId(), check.getTakenOn(), check.getCreatedAt(), Labels.split(check.getTags()),
                Labels.split(check.getSeason()), check.getCaption(), sends.countByCheckId(check.getId()),
                given.stream().mapToInt(Rating::stars).sum(), given,
                check.getRecognition(), pieces);
    }

    private Received received(Long userId, OutfitCheck check, Instant sentAt) {
        CheckRating mine = ratings.findByCheckIdAndRaterId(check.getId(), userId).orElse(null);
        Person from = users.findById(check.getUserId()).map(Person::from).orElseThrow(CheckService::missing);
        return new Received(check.getId(), from, sentAt, Labels.split(check.getTags()),
                Labels.split(check.getSeason()), check.getCaption(), mine == null ? 0 : mine.getStars(),
                !closed(check) && (mine == null || !mine.isChanged()));
    }
}
