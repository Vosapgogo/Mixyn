package com.mixyn.app.reminders;

import android.annotation.SuppressLint;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.TaskStackBuilder;
import android.content.Context;
import android.content.Intent;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.work.ExistingWorkPolicy;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.mixyn.app.R;
import com.mixyn.app.api.ApiClient;
import com.mixyn.app.api.MixynApi;
import com.mixyn.app.api.dto.CheckDto;
import com.mixyn.app.api.dto.ItemDto;
import com.mixyn.app.session.SessionStore;
import com.mixyn.app.ui.checks.CheckCameraActivity;
import com.mixyn.app.ui.main.MainActivity;
import com.mixyn.app.ui.reminders.UnwornActivity;

import java.io.IOException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

import retrofit2.Response;

/**
 * Runs once a day at the reminder time. The photo reminder comes unless today already has an
 * OutfitCHECK (also when the server can't be asked); the one about unworn pieces comes on Sundays, and
 * only if the server says there are some.
 */
public class ReminderWorker extends Worker {

    private static final String CHANNEL = "reminders";
    private static final int ID_DAILY = 1;
    private static final int ID_UNWORN = 2;
    private static final DayOfWeek UNWORN_DAY = DayOfWeek.SUNDAY;

    public ReminderWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();
        if (!new SessionStore(context).isLoggedIn()) return Result.success();
        MixynApi api = ApiClient.get(context);
        LocalDate today = LocalDate.now();
        if (Reminders.daily(context) && !photoTaken(api, today)) {
            show(context, ID_DAILY, context.getString(R.string.reminder_daily_title),
                    context.getString(R.string.reminder_daily_text), CheckCameraActivity.class);
        }
        if (Reminders.unworn(context) && today.getDayOfWeek() == UNWORN_DAY) {
            int waiting = unwornCount(api);
            if (waiting > 0) {
                show(context, ID_UNWORN,
                        context.getResources().getQuantityString(R.plurals.reminder_unworn_title, waiting, waiting),
                        context.getResources().getQuantityString(R.plurals.reminder_unworn_text, waiting),
                        UnwornActivity.class);
            }
        }
        Reminders.schedule(context, ExistingWorkPolicy.APPEND_OR_REPLACE);
        return Result.success();
    }

    private boolean photoTaken(MixynApi api, LocalDate today) {
        try {
            Response<List<CheckDto>> answer = api.checks(today.toString(), today.toString()).execute();
            if (answer.code() == 401) return true; // logged out elsewhere: stay quiet
            return answer.isSuccessful() && answer.body() != null && !answer.body().isEmpty();
        } catch (IOException e) {
            return false; // the server is off; the reminder is still worth sending
        }
    }

    private int unwornCount(MixynApi api) {
        try {
            Response<List<ItemDto>> answer = api.unworn().execute();
            return answer.isSuccessful() && answer.body() != null ? answer.body().size() : 0;
        } catch (IOException e) {
            return 0;
        }
    }

    @SuppressLint("MissingPermission") // checked with areNotificationsEnabled
    private void show(Context context, int id, String title, String text, Class<?> opens) {
        NotificationManagerCompat notifications = NotificationManagerCompat.from(context);
        if (!notifications.areNotificationsEnabled()) return;
        context.getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(
                CHANNEL, context.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_DEFAULT));
        // Back from the screen it opens leads into the app.
        PendingIntent tap = TaskStackBuilder.create(context)
                .addNextIntent(new Intent(context, MainActivity.class))
                .addNextIntent(new Intent(context, opens))
                .getPendingIntent(id, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        notifications.notify(id, new NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_hanger)
                .setColor(context.getColor(R.color.olive))
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(tap)
                .setAutoCancel(true)
                .build());
    }
}
