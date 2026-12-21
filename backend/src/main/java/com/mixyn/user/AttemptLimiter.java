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
 * Stops password guessing and mass sign-ups, as anyone may create an account: after a few wrong tries in
 * a quarter of an hour the next ones are refused for a while, and one address gets only a few new accounts
 * a day. A try is counted before it is checked and given back if it was right, so many tries sent at once
 * don't slip through. Kept in memory: a restart forgets it.
 */
@Component
public class AttemptLimiter {

    /** Wrong tries allowed for one account from one address, and from one address in all. */
    static final int PER_ACCOUNT = 5;
    static final int PER_ADDRESS = 20;
    static final long WINDOW_MS = 15 * 60_000;
    /** New accounts one address may create in a day: enough for a family on one Wi-Fi. */
    static final int NEW_ACCOUNTS = 5;
    static final long DAY_MS = 24 * 60 * 60_000L;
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

    /** Password codes mailed to one email in an hour, and asked for from one address. */
    static final int CODES_PER_EMAIL = 3;
    static final int CODES_PER_ADDRESS = 10;
    static final long HOUR_MS = 60 * 60_000L;

    /** Counts one mailed code, or refuses when this email or address has had enough for now. */
    public synchronized void code(String address, String email) {
        long now = clock.getAsLong();
        Deque<Long> fromAddress = recent("codes " + address, now, HOUR_MS);
        Deque<Long> forEmail = recent("code " + email.toLowerCase(Locale.ROOT), now, HOUR_MS);
        if (fromAddress.size() >= CODES_PER_ADDRESS || forEmail.size() >= CODES_PER_EMAIL) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "too_many_attempts",
                    "Too many codes. Try again in an hour.");
        }
        fromAddress.addLast(now);
        forEmail.addLast(now);
    }

    /** Runs a sign-up unless this address has made its new accounts for today. */
    public <T> T signUp(String address, Supplier<T> attempt) {
        String key = "new " + address;
        takeNewAccount(key);
        boolean made = false;
        try {
            T result = guard(address, null, attempt);
            made = true;
            return result;
        } finally {
            if (!made) {
                giveBack(key, null);
            }
        }
    }

    private synchronized void takeNewAccount(String key) {
        long now = clock.getAsLong();
        Deque<Long> made = recent(key, now, DAY_MS);
        if (made.size() >= NEW_ACCOUNTS) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "too_many_attempts",
                    "Too many new accounts from this network. Try again tomorrow.");
        }
        made.addLast(now);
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
            wrong = e.getCode().equals("invalid_credentials") || e.getCode().equals("email_taken")
                    || e.getCode().equals("wrong_code");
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
            tries.values().removeIf(times -> times.isEmpty() || times.peekLast() <= now - DAY_MS);
        }
        Deque<Long> fromAddress = recent(address, now, WINDOW_MS);
        Deque<Long> forAccount = account == null ? null : recent(account, now, WINDOW_MS);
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

    private Deque<Long> recent(String key, long now, long window) {
        Deque<Long> times = tries.computeIfAbsent(key, k -> new ArrayDeque<>());
        while (!times.isEmpty() && times.peekFirst() <= now - window) {
            times.pollFirst();
        }
        return times;
    }
}
