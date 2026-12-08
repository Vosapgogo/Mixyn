package com.mixyn.app.ui.checks;

import android.app.Activity;
import android.text.format.DateUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.mixyn.app.R;
import com.mixyn.app.api.ApiCallback;
import com.mixyn.app.api.ApiClient;
import com.mixyn.app.api.dto.ReceivedCheckDto;
import com.mixyn.app.ui.components.MixynAvatar;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** The cards of what friends sent, each with five stars to give: once, and one change of mind. */
public final class ReceivedCards {

    private ReceivedCards() {
    }

    /** Fills the list. {@code onRated} runs after a rating has been saved. */
    public static void show(Activity activity, ViewGroup list, List<ReceivedCheckDto> checks, Runnable onRated) {
        list.removeAllViews();
        for (ReceivedCheckDto check : checks) {
            View card = LayoutInflater.from(activity).inflate(R.layout.item_received_check, list, false);
            if (check.from.avatarUrl != null) {
                ((MixynAvatar) card.findViewById(R.id.received_avatar)).setPhoto(check.from.avatarUrl);
            }
            ((TextView) card.findViewById(R.id.received_name)).setText(check.from.name);
            long sent = Instant.parse(check.sentAt).toEpochMilli();
            long now = System.currentTimeMillis();
            ((TextView) card.findViewById(R.id.received_time)).setText(now - sent < DateUtils.MINUTE_IN_MILLIS
                    ? activity.getString(R.string.check_just_now)
                    : DateUtils.getRelativeTimeSpanString(sent, now,
                            DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE));
            CheckViews.photo(card.findViewById(R.id.received_photo), check.id);
            CheckViews.labels(card.findViewById(R.id.received_labels), check.tags, check.seasons);
            stars(activity, card, check, onRated);
            list.addView(card);
        }
    }

    private static void stars(Activity activity, View card, ReceivedCheckDto check, Runnable onRated) {
        LinearLayout row = card.findViewById(R.id.received_stars);
        row.removeAllViews();
        int size = activity.getResources().getDimensionPixelSize(R.dimen.icon_button_size);
        int padding = activity.getResources().getDimensionPixelSize(R.dimen.space_xs);
        for (int i = 1; i <= CheckViews.MAX_STARS; i++) {
            int stars = i;
            ImageButton star = new ImageButton(activity);
            star.setImageResource(i <= check.myStars ? R.drawable.ic_star : R.drawable.ic_star_empty);
            star.setScaleType(ImageButton.ScaleType.FIT_CENTER);
            star.setBackground(null);
            star.setPadding(padding, padding, padding, padding);
            star.setContentDescription(activity.getString(R.string.check_star, i));
            star.setSelected(i <= check.myStars);
            star.setEnabled(check.canRate);
            star.setOnClickListener(v -> rate(activity, card, check, stars, onRated));
            row.addView(star, new LinearLayout.LayoutParams(size, size));
        }
        TextView note = card.findViewById(R.id.received_note);
        if (check.myStars == 0) {
            note.setText(check.canRate ? activity.getString(R.string.check_rate, check.from.name)
                    : activity.getString(R.string.check_closed));
        } else {
            note.setText(check.canRate ? R.string.check_rated : R.string.check_rated_final);
        }
    }

    private static void rate(Activity activity, View card, ReceivedCheckDto check, int stars, Runnable onRated) {
        if (stars == check.myStars) return;
        ApiClient.get(activity).rateCheck(check.id, Map.of("stars", stars)).enqueue(new ApiCallback<>(activity) {
            @Override
            protected void onSuccess(@Nullable ReceivedCheckDto rated) {
                if (rated == null) return;
                check.myStars = rated.myStars;
                check.canRate = rated.canRate;
                stars(activity, card, check, onRated);
                onRated.run();
            }

            @Override
            protected void onError(@Nullable String code, @NonNull String message) {
                Toast.makeText(activity, message, Toast.LENGTH_SHORT).show();
            }
        });
    }
}
