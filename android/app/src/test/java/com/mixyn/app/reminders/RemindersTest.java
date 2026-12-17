package com.mixyn.app.reminders;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

public class RemindersTest {

    private static final ZoneId WARSAW = ZoneId.of("Europe/Warsaw");
    private static final LocalTime NINE = LocalTime.of(9, 0);

    private static ZonedDateTime at(int month, int day, int hour) {
        return ZonedDateTime.of(2026, month, day, hour, 0, 0, 0, WARSAW);
    }

    @Test
    public void beforeTheTimeItIsToday() {
        assertEquals(Duration.ofHours(2), Reminders.untilNext(at(12, 17, 7), NINE));
    }

    @Test
    public void atOrAfterTheTimeItIsTomorrow() {
        assertEquals(Duration.ofHours(24), Reminders.untilNext(at(12, 17, 9), NINE));
        assertEquals(Duration.ofHours(21), Reminders.untilNext(at(12, 17, 12), NINE));
    }

    @Test
    public void theClockChangeKeepsTheHour() {
        // On 25 October 2026 Warsaw's clocks go back, so that night is an hour longer.
        assertEquals(Duration.ofHours(25), Reminders.untilNext(at(10, 24, 9), NINE));
    }
}
