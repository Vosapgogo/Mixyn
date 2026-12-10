package com.mixyn.check;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mixyn.check.CheckDtos.Recap;
import com.mixyn.check.CheckDtos.RecapPerson;
import com.mixyn.check.CheckDtos.RecapPhoto;
import com.mixyn.common.ApiException;
import com.mixyn.friend.FriendDtos.Person;
import com.mixyn.friend.FriendService;
import com.mixyn.user.UserRepository;

/**
 * The monthly recap of the user and their friends, worked out when asked for. A photo's score is the sum of
 * its stars, a day's score the average of that day's photos, a month's the sum of its days. Only photos that
 * were sent count: one kept for the calendar alone had nobody to rate it and must not pull the day down.
 */
@Service
public class RecapService {

    static final int TOP = 3;
    private static final ZoneId ZONE = ZoneId.of("Europe/Kyiv");

    private final OutfitCheckRepository checks;
    private final CheckSendRepository sends;
    private final CheckRatingRepository ratings;
    private final FriendService friends;
    private final UserRepository users;
    private final Clock clock;

    @Autowired
    public RecapService(OutfitCheckRepository checks, CheckSendRepository sends, CheckRatingRepository ratings,
            FriendService friends, UserRepository users) {
        this(checks, sends, ratings, friends, users, Clock.system(ZONE));
    }

    RecapService(OutfitCheckRepository checks, CheckSendRepository sends, CheckRatingRepository ratings,
            FriendService friends, UserRepository users, Clock clock) {
        this.checks = checks;
        this.sends = sends;
        this.ratings = ratings;
        this.friends = friends;
        this.users = users;
        this.clock = clock;
    }

    /**
     * @param asked a month that is over, or null for the last one: a month's recap appears on the 1st of the
     *              next, by Kyiv time
     */
    @Transactional(readOnly = true)
    public Recap recap(Long userId, YearMonth asked) {
        YearMonth current = YearMonth.now(clock);
        YearMonth month = asked == null ? current.minusMonths(1) : asked;
        if (!month.isBefore(current)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "month_open", "That month isn't over yet");
        }
        Set<Long> people = new LinkedHashSet<>();
        people.add(userId);
        people.addAll(friends.friendIds(userId));

        record Standing(Person person, boolean me, double score) {
        }
        record Photo(OutfitCheck check, Person person, boolean me, int stars) {
        }
        List<Standing> standings = new ArrayList<>();
        List<Photo> photos = new ArrayList<>();
        for (Long id : people) {
            Person person = users.findById(id).map(Person::from).orElse(null);
            if (person == null) {
                continue;
            }
            boolean me = id.equals(userId);
            Map<LocalDate, List<Integer>> days = new LinkedHashMap<>();
            for (OutfitCheck check : checks.findByUserIdAndTakenOnBetweenOrderByCreatedAt(id, month.atDay(1),
                    month.atEndOfMonth())) {
                if (sends.countByCheckId(check.getId()) == 0) {
                    continue;
                }
                int stars = ratings.findByCheckIdOrderById(check.getId()).stream()
                        .mapToInt(CheckRating::getStars).sum();
                days.computeIfAbsent(check.getTakenOn(), day -> new ArrayList<>()).add(stars);
                // A friend's photo is shown only to those it was sent to.
                if (stars > 0 && (me || sends.existsByCheckIdAndRecipientId(check.getId(), userId))) {
                    photos.add(new Photo(check, person, me, stars));
                }
            }
            double score = days.values().stream()
                    .mapToDouble(day -> day.stream().collect(Collectors.averagingInt(Integer::intValue)))
                    .sum();
            if (score > 0) {
                standings.add(new Standing(person, me, score));
            }
        }
        return new Recap(month.toString(),
                standings.stream()
                        .sorted(Comparator.comparingDouble(Standing::score).reversed()
                                .thenComparing(standing -> standing.person().name()))
                        .limit(TOP)
                        .map(standing -> new RecapPerson(standing.person(), standing.me(),
                                (int) Math.round(standing.score())))
                        .toList(),
                photos.stream()
                        .sorted(Comparator.comparingInt(Photo::stars).reversed()
                                .thenComparing(photo -> photo.check().getCreatedAt()))
                        .limit(TOP)
                        .map(photo -> new RecapPhoto(photo.check().getId(), photo.person(), photo.me(), photo.stars()))
                        .toList());
    }
}
