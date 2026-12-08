package com.mixyn.ai;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Everyone shares one small free AI quota, so each user gets a daily number of AI requests. Whoever is
 * being served is noted on the thread; GeminiJson then spends from that user's day. Over the limit the
 * app behaves as when the AI is unavailable. Kept in memory: a restart starts the day again.
 */
@Component
public class AiBudget {

    private static final ZoneId ZONE = ZoneId.of("Europe/Kyiv");

    private final ThreadLocal<Long> user = new ThreadLocal<>();
    private final Map<Long, Integer> used = new HashMap<>();
    private final int dailyLimit;
    private final Supplier<LocalDate> today;
    private LocalDate day;

    @Autowired
    public AiBudget(@Value("${mixyn.ai-daily-limit}") int dailyLimit) {
        this(dailyLimit, () -> LocalDate.now(ZONE));
    }

    AiBudget(int dailyLimit, Supplier<LocalDate> today) {
        this.dailyLimit = dailyLimit;
        this.today = today;
    }

    /** Requests made on this thread from now on are this user's; null for nobody's. */
    public void forUser(Long userId) {
        if (userId == null) {
            user.remove();
        } else {
            user.set(userId);
        }
    }

    /** Takes one request from the current user's day; false when there is none left. */
    synchronized boolean spend() {
        Long userId = user.get();
        if (userId == null || dailyLimit <= 0) {
            return true;
        }
        LocalDate now = today.get();
        if (!now.equals(day)) {
            day = now;
            used.clear();
        }
        int count = used.getOrDefault(userId, 0);
        if (count >= dailyLimit) {
            return false;
        }
        used.put(userId, count + 1);
        return true;
    }
}
