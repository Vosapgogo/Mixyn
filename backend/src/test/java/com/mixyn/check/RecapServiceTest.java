package com.mixyn.check;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.mixyn.check.CheckDtos.Recap;
import com.mixyn.common.ApiException;
import com.mixyn.friend.FriendService;
import com.mixyn.user.User;
import com.mixyn.user.UserRepository;

/** Who leads a month and which photos it keeps. */
class RecapServiceTest {

    private static final long KOKO = 1;
    private static final long MIRA = 2;

    private final OutfitCheckRepository checks = mock(OutfitCheckRepository.class);
    private final CheckSendRepository sends = mock(CheckSendRepository.class);
    private final CheckRatingRepository ratings = mock(CheckRatingRepository.class);
    private final FriendService friends = mock(FriendService.class);
    private final UserRepository users = mock(UserRepository.class);
    private final List<OutfitCheck> kokos = new ArrayList<>();
    private final List<OutfitCheck> miras = new ArrayList<>();
    private long nextId = 1;

    private RecapService serviceAt(String now) {
        return new RecapService(checks, sends, ratings, friends, users,
                Clock.fixed(Instant.parse(now), ZoneId.of("Europe/Kyiv")));
    }

    @BeforeEach
    void setUp() {
        for (long id : new long[] {KOKO, MIRA}) {
            User user = new User(id == KOKO ? "Koko" : "Mira", id + "@example.com", "hash", "Kyiv", "Ukraine",
                    50.45, 30.52);
            ReflectionTestUtils.setField(user, "id", id);
            when(users.findById(id)).thenReturn(Optional.of(user));
        }
        when(friends.friendIds(KOKO)).thenReturn(Set.of(MIRA));
        when(checks.findByUserIdAndTakenOnBetweenOrderByCreatedAt(any(), any(), any())).thenAnswer(call -> {
            LocalDate from = call.getArgument(1);
            LocalDate to = call.getArgument(2);
            return (call.<Long>getArgument(0) == KOKO ? kokos : miras).stream()
                    .filter(c -> !c.getTakenOn().isBefore(from) && !c.getTakenOn().isAfter(to)).toList();
        });
    }

    /** A photo of one day with the given stars, sent to someone or not, to Koko or not. */
    private long photo(List<OutfitCheck> whose, int day, boolean sent, boolean toKoko, int... stars) {
        long id = nextId++;
        OutfitCheck check = new OutfitCheck(whose == kokos ? KOKO : MIRA, LocalDate.of(2026, 11, day), "a", "b",
                Instant.parse("2026-11-01T00:00:00Z").plusSeconds(id));
        ReflectionTestUtils.setField(check, "id", id);
        whose.add(check);
        when(sends.countByCheckId(id)).thenReturn(sent ? 1L : 0L);
        when(sends.existsByCheckIdAndRecipientId(id, KOKO)).thenReturn(toKoko);
        List<CheckRating> given = new ArrayList<>();
        for (int i = 0; i < stars.length; i++) given.add(new CheckRating(id, 100L + i, stars[i]));
        when(ratings.findByCheckIdOrderById(id)).thenReturn(given);
        return id;
    }

    @Test
    void aDayIsTheAverageOfItsPhotosAndTheMonthTheSumOfItsDays() {
        photo(kokos, 3, true, false, 5, 5); // 10
        photo(kokos, 3, true, false, 4); // 4: the day is 7
        photo(kokos, 3, false, false); // never sent: not in the average
        photo(kokos, 4, true, false, 2); // 2
        photo(miras, 5, true, true, 5, 5); // 10

        Recap recap = serviceAt("2026-12-01T10:00:00Z").recap(KOKO, null);

        assertEquals("2026-11", recap.month());
        assertEquals(List.of("Mira", "Koko"), recap.people().stream().map(p -> p.person().name()).toList());
        assertEquals(List.of(10, 9), recap.people().stream().map(p -> p.stars()).toList());
        assertEquals(true, recap.people().get(1).me());
    }

    @Test
    void theBestPhotosAreOnlyOnesTheUserTookOrWasSent() {
        long own = photo(kokos, 1, true, false, 3);
        photo(miras, 2, true, false, 5, 5, 5); // sent to someone else
        long sentToKoko = photo(miras, 3, true, true, 4);
        photo(kokos, 4, true, false); // no stars

        Recap recap = serviceAt("2026-12-01T10:00:00Z").recap(KOKO, null);

        assertEquals(List.of(sentToKoko, own), recap.photos().stream().map(p -> p.checkId()).toList());
        assertEquals(19, recap.people().get(0).stars()); // the unseen photo still counts for Mira
    }

    @Test
    void aMonthAppearsOnTheFirstByKyivTime() {
        // 30 November, 21:00 UTC is 23:00 in Kyiv: November is not over.
        assertEquals("2026-10", serviceAt("2026-11-30T21:00:00Z").recap(KOKO, null).month());
        assertEquals("2026-11", serviceAt("2026-11-30T22:30:00Z").recap(KOKO, null).month());
        assertEquals("month_open", assertThrows(ApiException.class,
                () -> serviceAt("2026-12-10T10:00:00Z").recap(KOKO, YearMonth.of(2026, 12))).getCode());
    }
}
