package com.mixyn.app.reminders;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.work.ExistingWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;

import java.time.Duration;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.concurrent.TimeUnit;

/**
 * The two reminders of the profile (the daily outfit photo, and once a week the pieces that aren't
 * worn) and the time both come at. While one of them is on, one piece of background work waits for that
 * time; when it has run it books the next day (see ReminderWorker).
 */
public final class Reminders {

    private static final String PREFS = "mixyn_reminders";
    private static final String KEY_DAILY = "daily";
    private static final String KEY_UNWORN = "unworn";
    private static final String KEY_MINUTES = "minutes";
    private static final int DEFAULT_MINUTES = 9 * 60;
    private static final String WORK = "reminders";

    private Reminders() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean daily(Context context) {
        return prefs(context).getBoolean(KEY_DAILY, false);
    }

    public static boolean unworn(Context context) {
        return prefs(context).getBoolean(KEY_UNWORN, false);
    }

    public static LocalTime time(Context context) {
        int minutes = prefs(context).getInt(KEY_MINUTES, DEFAULT_MINUTES);
        return LocalTime.of(minutes / 60, minutes % 60);
    }

    public static void setDaily(Context context, boolean on) {
        prefs(context).edit().putBoolean(KEY_DAILY, on).apply();
        schedule(context, ExistingWorkPolicy.REPLACE);
    }

    public static void setUnworn(Context context, boolean on) {
        prefs(context).edit().putBoolean(KEY_UNWORN, on).apply();
        schedule(context, ExistingWorkPolicy.REPLACE);
    }

    public static void setTime(Context context, LocalTime time) {
        prefs(context).edit().putInt(KEY_MINUTES, time.getHour() * 60 + time.getMinute()).apply();
        schedule(context, ExistingWorkPolicy.REPLACE);
    }

    /** Logging out or deleting the account: nothing is left to remind about. */
    public static void clear(Context context) {
        prefs(context).edit().clear().apply();
        WorkManager.getInstance(context).cancelUniqueWork(WORK);
    }

    /** Books the next run, or cancels it when both reminders are off. */
    static void schedule(Context context, ExistingWorkPolicy policy) {
        WorkManager work = WorkManager.getInstance(context);
        if (!daily(context) && !unworn(context)) {
            work.cancelUniqueWork(WORK);
            return;
        }
        Duration wait = untilNext(ZonedDateTime.now(), time(context));
        work.enqueueUniqueWork(WORK, policy, new OneTimeWorkRequest.Builder(ReminderWorker.class)
                .setInitialDelay(wait.toMillis(), TimeUnit.MILLISECONDS)
                .build());
    }

    /** How long from now until the clock next shows this time: later today, or else tomorrow. */
    static Duration untilNext(ZonedDateTime now, LocalTime time) {
        ZonedDateTime next = now.with(time);
        if (!next.isAfter(now)) next = now.plusDays(1).with(time);
        return Duration.between(now, next);
    }
}
