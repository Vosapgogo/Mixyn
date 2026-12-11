package com.mixyn.app.ui.checks;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.mixyn.app.R;
import com.mixyn.app.api.ApiCallback;
import com.mixyn.app.api.ApiClient;
import com.mixyn.app.api.MixynApi;
import com.mixyn.app.api.dto.CheckDto;
import com.mixyn.app.api.dto.WeatherDto;
import com.mixyn.app.ui.base.BaseActivity;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.Locale;

/**
 * A fresh OutfitCHECK, on the card a new outfit gets: it is already in the calendar; here it gets its
 * categories and season and is sent to friends. The card shows the person cut out, as the calendar does;
 * friends get the photo as taken. Retake throws it away.
 */
public class CheckActivity extends BaseActivity {

    private static final String EXTRA_ID = "check_id";
    private static final String KEY_CATEGORY = "check_category";
    private static final String KEY_SEASON = "check_season";

    private MixynApi api;
    private long checkId;
    private TextView category;
    private TextView season;
    private static final DateTimeFormatter TODAY = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH);
    private View retake;
    @Nullable
    private CheckDto check;
    private int asked;
    private final Runnable askAgain = () -> {
        asked++;
        load();
    };

    public static Intent of(Context context, long checkId) {
        return new Intent(context, CheckActivity.class).putExtra(EXTRA_ID, checkId);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_check);
        api = ApiClient.get(this);
        checkId = getIntent().getLongExtra(EXTRA_ID, 0);
        category = findViewById(R.id.check_category_label);
        season = findViewById(R.id.check_season_label);
        retake = findViewById(R.id.check_retake);
        ((TextView) findViewById(R.id.check_title)).setText(R.string.outfit_new_title);
        findViewById(R.id.check_back).setOnClickListener(v -> finish());
        findViewById(R.id.check_share).setOnClickListener(v -> startActivity(SendToActivity.of(this, checkId)));
        CheckViews.cutout(findViewById(R.id.check_photo), checkId);
        showToday();

        findViewById(R.id.check_row_category).setOnClickListener(v -> {
            if (check != null) CheckViews.choose(this, KEY_CATEGORY, R.string.outfit_category_title, R.array.tag_names,
                    R.array.tag_colors, check.tags);
        });
        findViewById(R.id.check_row_season).setOnClickListener(v -> {
            if (check != null) CheckViews.choose(this, KEY_SEASON, R.string.item_season_title,
                    R.array.season_names, 0, check.seasons);
        });
        CheckViews.onChosen(this, KEY_CATEGORY, R.array.tag_names, values -> change("tags", values));
        CheckViews.onChosen(this, KEY_SEASON, R.array.season_names, values -> change("seasons", values));
        retake.setOnClickListener(v -> retake());
        findViewById(R.id.check_send).setOnClickListener(v -> startActivity(SendToActivity.of(this, checkId)));
    }

    @Override
    protected void onResume() {
        super.onResume();
        asked = 0;
        load();
    }

    @Override
    protected void onPause() {
        category.removeCallbacks(askAgain);
        super.onPause();
    }

    /** "Tuesday, 29 September · 4° cloudy"; just the day while, or if, the weather isn't known. */
    private void showToday() {
        TextView subtitle = findViewById(R.id.check_subtitle);
        String today = LocalDate.now().format(TODAY);
        subtitle.setText(today);
        api.weather().enqueue(new ApiCallback<>(this) {
            @Override
            protected void onSuccess(@Nullable WeatherDto now) {
                if (now == null) return;
                subtitle.setText(getString(R.string.outfit_date_weather, today,
                        getString(R.string.outfit_weather, now.temperature, now.sky)));
            }

            @Override
            protected void onError(@Nullable String code, @NonNull String message) {
                // The day alone is enough.
            }
        });
    }

    private void load() {
        api.check(checkId).enqueue(new ApiCallback<>(this) {
            @Override
            protected void onSuccess(@Nullable CheckDto loaded) {
                if (loaded == null) return;
                show(loaded);
                category.removeCallbacks(askAgain);
                if (CheckPieces.pending(loaded) && asked < CheckPieces.ASK_AGAIN_TIMES) {
                    category.postDelayed(askAgain, CheckPieces.ASK_AGAIN_MS);
                }
            }

            @Override
            protected void onError(@Nullable String code, @NonNull String message) {
                toast(message);
            }
        });
    }

    private void show(CheckDto loaded) {
        check = loaded;
        CheckPieces.show(this, loaded, asked >= CheckPieces.ASK_AGAIN_TIMES);
        category.setText(loaded.tags.isEmpty()
                ? getString(R.string.outfit_category_empty) : String.join(getString(R.string.tags_joined_separator), loaded.tags));
        season.setText(loaded.seasons.isEmpty()
                ? getString(R.string.item_season_empty)
                : String.join(getString(R.string.tags_joined_separator), loaded.seasons));
    }

    private void change(String field, Object value) {
        api.changeCheck(checkId, Collections.singletonMap(field, value)).enqueue(new ApiCallback<>(this) {
            @Override
            protected void onSuccess(@Nullable CheckDto changed) {
                if (changed != null) show(changed);
            }

            @Override
            protected void onError(@Nullable String code, @NonNull String message) {
                toast(message);
            }
        });
    }

    private void retake() {
        retake.setEnabled(false);
        api.deleteCheck(checkId).enqueue(new ApiCallback<>(this) {
            @Override
            protected void onSuccess(@Nullable Void body) {
                CheckCameraActivity.start(CheckActivity.this);
                finish();
            }

            @Override
            protected void onError(@Nullable String code, @NonNull String message) {
                retake.setEnabled(true);
                toast(message);
            }
        });
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
