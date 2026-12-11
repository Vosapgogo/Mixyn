package com.mixyn.app.ui.checks;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.mixyn.app.R;
import com.mixyn.app.api.ApiCallback;
import com.mixyn.app.api.ApiClient;
import com.mixyn.app.api.dto.CheckDto;
import com.mixyn.app.ui.base.BaseActivity;
import com.mixyn.app.ui.friends.PersonRow;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * The user's own OutfitCHECKs of one day, the last one first on screen, on the same card as an outfit:
 * category and season can be changed, who gave how many stars is shown (only the author sees it), and the
 * photo can be sent or deleted.
 */
public class MyCheckActivity extends BaseActivity {

    private static final String EXTRA_DATE = "date";
    private static final String STATE_SHOWN = "shown";
    private static final String KEY_CATEGORY = "my_check_category";
    private static final String KEY_SEASON = "my_check_season";
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH);

    private String date;
    private long shownId;
    @Nullable
    private CheckDto shownCheck;
    private int asked;
    private final Runnable askAgain = () -> {
        asked++;
        load();
    };

    public static Intent of(Context context, LocalDate date) {
        return new Intent(context, MyCheckActivity.class).putExtra(EXTRA_DATE, date.toString());
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_my_check);
        date = getIntent().getStringExtra(EXTRA_DATE);
        if (savedInstanceState != null) shownId = savedInstanceState.getLong(STATE_SHOWN);
        ((TextView) findViewById(R.id.my_check_title)).setText(R.string.check_title);
        ((TextView) findViewById(R.id.my_check_subtitle))
                .setText(getString(R.string.check_taken_on, LocalDate.parse(date).format(DAY)));
        findViewById(R.id.my_check_back).setOnClickListener(v -> finish());
        findViewById(R.id.my_check_share).setOnClickListener(v -> {
            if (shownId != 0) startActivity(SendToActivity.of(this, shownId));
        });
        findViewById(R.id.my_check_row_category).setOnClickListener(v -> {
            if (shownCheck != null) CheckViews.choose(this, KEY_CATEGORY, R.string.outfit_category_title,
                    R.array.tag_names, R.array.tag_colors, shownCheck.tags);
        });
        findViewById(R.id.my_check_row_season).setOnClickListener(v -> {
            if (shownCheck != null) CheckViews.choose(this, KEY_SEASON, R.string.item_season_title,
                    R.array.season_names, 0, shownCheck.seasons);
        });
        CheckViews.onChosen(this, KEY_CATEGORY, R.array.tag_names, values -> change("tags", values));
        CheckViews.onChosen(this, KEY_SEASON, R.array.season_names, values -> change("seasons", values));
        findViewById(R.id.my_check_delete).setOnClickListener(v -> confirmDelete());
    }

    @Override
    protected void onResume() {
        super.onResume();
        asked = 0;
        load();
    }

    @Override
    protected void onPause() {
        findViewById(R.id.my_check_title).removeCallbacks(askAgain);
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putLong(STATE_SHOWN, shownId);
    }

    private void load() {
        ApiClient.get(this).checks(date, date).enqueue(new ApiCallback<>(this) {
            @Override
            protected void onSuccess(@Nullable List<CheckDto> checks) {
                if (checks == null) return;
                if (checks.isEmpty()) {
                    finish();
                    return;
                }
                CheckDto shown = checks.get(checks.size() - 1);
                for (CheckDto check : checks) if (check.id == shownId) shown = check;
                showOthers(checks);
                show(shown);
                View ticker = findViewById(R.id.my_check_title);
                ticker.removeCallbacks(askAgain);
                if (CheckPieces.pending(shown) && asked < CheckPieces.ASK_AGAIN_TIMES) {
                    ticker.postDelayed(askAgain, CheckPieces.ASK_AGAIN_MS);
                }
            }

            @Override
            protected void onError(@Nullable String code, @NonNull String message) {
                toast(message);
            }
        });
    }

    private void showOthers(List<CheckDto> checks) {
        LinearLayout row = findViewById(R.id.my_check_others);
        row.removeAllViews();
        row.setVisibility(checks.size() > 1 ? View.VISIBLE : View.GONE);
        if (checks.size() < 2) return;
        int size = getResources().getDimensionPixelSize(R.dimen.tile_height);
        int gap = getResources().getDimensionPixelSize(R.dimen.space_xxs);
        for (CheckDto check : checks) {
            ImageView thumb = new ImageView(this);
            thumb.setBackgroundResource(R.drawable.bg_card_photo_soft);
            thumb.setPadding(gap, gap, gap, gap);
            thumb.setContentDescription(getString(R.string.check_photo));
            thumb.setTag(check.id);
            thumb.setOnClickListener(v -> show(check));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(size, size);
            params.setMargins(gap, 0, gap, 0);
            row.addView(thumb, params);
            CheckViews.cutout(thumb, check.id);
        }
    }

    private void show(CheckDto check) {
        shownId = check.id;
        shownCheck = check;
        CheckPieces.show(this, check, asked >= CheckPieces.ASK_AGAIN_TIMES);
        CheckViews.cutout(findViewById(R.id.my_check_photo), check.id);
        LinearLayout others = findViewById(R.id.my_check_others);
        for (int i = 0; i < others.getChildCount(); i++) {
            View thumb = others.getChildAt(i);
            thumb.setAlpha(Long.valueOf(check.id).equals(thumb.getTag()) ? 1f : 0.45f);
        }
        setRow(R.id.my_check_category_label, check.tags, R.string.outfit_category_empty);
        setRow(R.id.my_check_season_label, check.seasons, R.string.item_season_empty);
        ((TextView) findViewById(R.id.my_check_total)).setText(getString(R.string.check_total, check.stars));

        ViewGroup ratings = findViewById(R.id.my_check_ratings);
        ratings.removeAllViews();
        ratings.setVisibility(check.ratings.isEmpty() ? View.GONE : View.VISIBLE);
        for (CheckDto.Rating rating : check.ratings) {
            View row = PersonRow.add(ratings, rating.person, null);
            LinearLayout stars = row.findViewById(R.id.person_stars);
            stars.setVisibility(View.VISIBLE);
            CheckViews.smallStars(stars, rating.stars);
        }
        TextView nobody = findViewById(R.id.my_check_nobody);
        nobody.setVisibility(check.ratings.isEmpty() ? View.VISIBLE : View.GONE);
        nobody.setText(check.sentTo == 0 ? R.string.check_not_sent : R.string.check_no_ratings);

        View send = findViewById(R.id.my_check_send);
        send.setVisibility(check.sentTo == 0 ? View.VISIBLE : View.GONE);
        send.setOnClickListener(v -> startActivity(SendToActivity.of(this, check.id)));
    }

    private void setRow(int labelId, List<String> values, @StringRes int emptyText) {
        ((TextView) findViewById(labelId)).setText(values.isEmpty()
                ? getString(emptyText) : String.join(getString(R.string.tags_joined_separator), values));
    }

    private void change(String field, ArrayList<String> values) {
        ApiClient.get(this).changeCheck(shownId, Collections.singletonMap(field, values))
                .enqueue(new ApiCallback<>(this) {
                    @Override
                    protected void onSuccess(@Nullable CheckDto changed) {
                        load();
                    }

                    @Override
                    protected void onError(@Nullable String code, @NonNull String message) {
                        toast(message);
                    }
                });
    }

    private void confirmDelete() {
        if (shownId == 0) return;
        long id = shownId;
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.check_delete)
                .setMessage(R.string.check_delete_message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.check_delete, (dialog, which) -> ApiClient.get(this).deleteCheck(id)
                        .enqueue(new ApiCallback<>(this) {
                            @Override
                            protected void onSuccess(@Nullable Void body) {
                                shownId = 0;
                                load();
                            }

                            @Override
                            protected void onError(@Nullable String code, @NonNull String message) {
                                toast(message);
                            }
                        }))
                .show();
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
