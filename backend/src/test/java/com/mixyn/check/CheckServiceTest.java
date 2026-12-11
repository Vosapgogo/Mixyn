package com.mixyn.check;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.mixyn.ai.CutoutService;
import com.mixyn.ai.PieceMatcher;
import com.mixyn.ai.PieceMatcher.Match;
import com.mixyn.common.ApiException;
import com.mixyn.friend.FriendService;
import com.mixyn.item.Item;
import com.mixyn.item.ItemRepository;
import com.mixyn.item.ItemType;
import com.mixyn.storage.ImageStorage;
import com.mixyn.user.User;
import com.mixyn.user.UserRepository;

/** Who sees a photo, who may rate it and how often. */
class CheckServiceTest {

    private static final long KOKO = 1;
    private static final long MIRA = 2;
    private static final long STRANGER = 3;

    private final OutfitCheckRepository checks = mock(OutfitCheckRepository.class);
    private final CheckSendRepository sends = mock(CheckSendRepository.class);
    private final CheckRatingRepository ratings = mock(CheckRatingRepository.class);
    private final PrivatePhotos photos = mock(PrivatePhotos.class);
    private final FriendService friends = mock(FriendService.class);
    private final UserRepository users = mock(UserRepository.class);
    private final ItemRepository items = mock(ItemRepository.class);
    private final PieceMatcher matcher = mock(PieceMatcher.class);
    private final List<CheckRating> given = new ArrayList<>();
    private final CheckService service = serviceAt("2026-12-08T12:00:00Z");
    private final OutfitCheck check = new OutfitCheck(KOKO, LocalDate.of(2026, 12, 8), "a.jpg", "a.png", Instant.now());

    private CheckService serviceAt(String now) {
        return new CheckService(checks, sends, ratings, photos, mock(CutoutService.class), mock(ImageStorage.class),
                friends, users, items, matcher, Runnable::run, Clock.fixed(Instant.parse(now), ZoneId.of("Europe/Kyiv")));
    }

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(check, "id", 10L);
        when(checks.findById(10L)).thenReturn(Optional.of(check));
        when(photos.read("a.jpg")).thenReturn(new byte[] {1});
        when(photos.read("a.png")).thenReturn(new byte[] {2});
        for (long id : new long[] {KOKO, MIRA, STRANGER}) {
            User user = new User("U" + id, id + "@example.com", "hash", "Kyiv", "Ukraine", 50.45, 30.52);
            ReflectionTestUtils.setField(user, "id", id);
            when(users.findById(id)).thenReturn(Optional.of(user));
        }
        when(friends.friendIds(MIRA)).thenReturn(Set.of(KOKO));
        when(friends.friendIds(KOKO)).thenReturn(Set.of(MIRA));
        when(sends.existsByCheckIdAndRecipientId(10L, MIRA)).thenReturn(true);
        when(ratings.save(any())).thenAnswer(call -> {
            given.add(call.getArgument(0));
            return call.getArgument(0);
        });
        when(ratings.findByCheckIdAndRaterId(any(), any())).thenAnswer(call -> given.stream()
                .filter(rating -> rating.getRaterId().equals(call.getArgument(1))).findFirst());
        when(ratings.findByCheckIdOrderById(10L)).thenReturn(given);
    }

    @Test
    void whatTheAiFindsIsOnTheCheckAndOnlyTheOwnersPiecesCanBeTicked() {
        Item shirt = new Item(KOKO, "shirt.png", ItemType.SHIRT, null, List.of());
        ReflectionTestUtils.setField(shirt, "id", 5L);
        when(items.findByUserIdOrderByCreatedAtDesc(KOKO)).thenReturn(List.of(shirt));
        when(items.findAllById(any())).thenReturn(List.of(shirt));
        when(checks.save(check)).thenReturn(check);
        when(matcher.match(any(), any(), any())).thenReturn(Optional.of(new Match(Set.of(5L), true)));

        service.recognize(KOKO, 10L, new byte[] {3});
        assertEquals("PARTIAL", service.get(KOKO, 10L).recognition()); // something she wears isn't there
        assertEquals(5L, service.get(KOKO, 10L).pieces().get(0).id());

        assertEquals("not_yours",
                assertThrows(ApiException.class, () -> service.setPieces(KOKO, 10L, List.of(6L))).getCode());
        assertEquals("DONE", service.setPieces(KOKO, 10L, List.of()).recognition());
        assertThrows(ApiException.class, () -> service.recognize(MIRA, 10L, new byte[] {3}));
    }

    @Test
    void whenTheAiGivesNoAnswerTheUserIsLeftToTickThePieces() {
        when(checks.save(check)).thenReturn(check);
        Item shirt = new Item(KOKO, "shirt.png", ItemType.SHIRT, null, List.of());
        ReflectionTestUtils.setField(shirt, "id", 5L);
        when(items.findByUserIdOrderByCreatedAtDesc(KOKO)).thenReturn(List.of(shirt));
        when(matcher.match(any(), any(), any())).thenReturn(Optional.empty());

        service.recognize(KOKO, 10L, new byte[] {3});

        assertEquals("FAILED", service.get(KOKO, 10L).recognition());
    }

    @Test
    void onlyTheAuthorAndAFriendItWasSentToSeeThePhoto() {
        assertArrayEquals(new byte[] {1}, service.photo(KOKO, 10L));
        assertArrayEquals(new byte[] {1}, service.photo(MIRA, 10L));
        assertEquals("not_found", assertThrows(ApiException.class, () -> service.photo(STRANGER, 10L)).getCode());
        // The cut-out is the author's calendar picture: even the friend it was sent to doesn't get it.
        assertArrayEquals(new byte[] {2}, service.cutout(KOKO, 10L));
        assertThrows(ApiException.class, () -> service.cutout(MIRA, 10L));

        when(friends.friendIds(MIRA)).thenReturn(Set.of()); // no longer friends
        assertThrows(ApiException.class, () -> service.photo(MIRA, 10L));
        assertThrows(ApiException.class, () -> service.rate(MIRA, 10L, 5));
    }

    @Test
    void aRatingCanBeChangedOnce() {
        assertTrue(service.rate(MIRA, 10L, 3).canRate());
        assertTrue(service.rate(MIRA, 10L, 3).canRate()); // the same stars again are no change
        assertFalse(service.rate(MIRA, 10L, 5).canRate());
        assertEquals("already_changed",
                assertThrows(ApiException.class, () -> service.rate(MIRA, 10L, 1)).getCode());

        assertEquals(1, given.size());
        assertEquals(5, service.get(KOKO, 10L).stars());
    }

    @Test
    void nobodyRatesTheirOwnPhotoOrAClosedMonth() {
        assertEquals("own_photo", assertThrows(ApiException.class, () -> service.rate(KOKO, 10L, 5)).getCode());
        // 1 January, 00:30 in Kyiv: December is over.
        assertEquals("month_closed", assertThrows(ApiException.class,
                () -> serviceAt("2026-12-31T22:30:00Z").rate(MIRA, 10L, 5)).getCode());
        assertTrue(given.isEmpty());
    }

    @Test
    void sendingGoesToFriendsOnlyAndOnlyTheAuthorSendsOrDeletes() {
        assertEquals("not_friends",
                assertThrows(ApiException.class, () -> service.send(KOKO, 10L, List.of(STRANGER))).getCode());
        assertThrows(ApiException.class, () -> service.send(MIRA, 10L, List.of(KOKO)));
        assertThrows(ApiException.class, () -> service.delete(MIRA, 10L));

        service.delete(KOKO, 10L);

        verify(checks).delete(check);
        verify(photos).delete("a.jpg");
        verify(photos).delete("a.png");
    }
}
