package com.mixyn.user;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.mixyn.common.ApiException;

/**
 * Stops password and invite code guessing: after a few wrong tries in a quarter of an hour the next
 * ones are refused for a while. A try is counted before it is checked and given back if it was right,
 * so many tries sent at once don't slip through. Kept in memory: a restart forgets it.
 */
@Component
public class AttemptLimiter {

    /** Wrong tries allowed for one account from one address, and from one address in all. */
    static final int PER_ACCOUNT = 5;
    static final int PER_ADDRESS = 20;
    static final long WINDOW_MS = 15 * 60_000;
    private static final int MAX_KEYS = 10_000;

    private final Map<String, Deque<Long>> tries = new HashMap<>();
    private final LongSupplier clock;

    @Autowired
    public AttemptLimiter() {
        this(System::currentTimeMillis);
    }

    AttemptLimiter(LongSupplier clock) {
        this.clock = clock;
    }

    /**
     * Runs a log-in or sign-up unless there have been too many wrong ones.
     *
     * @param email the account being tried, or null when there is none yet (sign-up)
     */
    public <T> T guard(String address, String email, Supplier<T> attempt) {
        String account = email == null ? null : address + " " + email.toLowerCase(Locale.ROOT);
        take(address, account);
        boolean wrong = false;
        try {
            T result = attempt.get();
            if (account != null) {
                forget(account); // the right password clears the earlier slips
            }
            return result;
        } catch (ApiException e) {
            wrong = e.getCode().equals("invalid_credentials") || e.getCode().equals("invalid_invite");
            throw e;
        } finally {
            if (!wrong) {
                giveBack(address, account);
            }
        }
    }

    private synchronized void take(String address, String account) {
        long now = clock.getAsLong();
        if (tries.size() > MAX_KEYS) {
            tries.values().removeIf(times -> times.isEmpty() || times.peekLast() <= now - WINDOW_MS);
        }
        Deque<Long> fromAddress = recent(address, now);
        Deque<Long> forAccount = account == null ? null : recent(account, now);
        if (fromAddress.size() >= PER_ADDRESS || (forAccount != null && forAccount.size() >= PER_ACCOUNT)) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "too_many_attempts",
                    "Too many tries. Wait 15 minutes and try again.");
        }
        fromAddress.addLast(now);
        if (forAccount != null) {
            forAccount.addLast(now);
        }
    }

    private synchronized void giveBack(String address, String account) {
        poll(address);
        if (account != null) {
            poll(account);
        }
    }

    private synchronized void forget(String account) {
        tries.remove(account);
    }

    private void poll(String key) {
        Deque<Long> times = tries.get(key);
        if (times != null) {
            times.pollLast();
        }
    }

    private Deque<Long> recent(String key, long now) {
        Deque<Long> times = tries.computeIfAbsent(key, k -> new ArrayDeque<>());
        while (!times.isEmpty() && times.peekFirst() <= now - WINDOW_MS) {
            times.pollFirst();
        }
        return times;
    }
}
