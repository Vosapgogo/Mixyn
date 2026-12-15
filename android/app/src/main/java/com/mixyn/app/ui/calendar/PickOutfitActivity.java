package com.mixyn.app.ui.calendar;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.mixyn.app.R;
import com.mixyn.app.api.ApiCallback;
import com.mixyn.app.api.ApiClient;
import com.mixyn.app.api.MixynApi;
import com.mixyn.app.api.dto.CalendarDayDto;
import com.mixyn.app.api.dto.OutfitDto;
import com.mixyn.app.session.SessionStore;
import com.mixyn.app.ui.base.BaseActivity;
import com.mixyn.app.ui.components.MixynBackHeader;
import com.mixyn.app.ui.main.OutfitsAdapter;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** "Pick a saved outfit" for a day of the calendar: the saved outfits, and one tap puts it on that day. */
public class PickOutfitActivity extends BaseActivity {

    private static final String EXTRA_DATE = "date";
    private static final int COLUMNS = 2;
    private static final DateTimeFormatter SHORT_DAY = DateTimeFormatter.ofPattern("EEE d", Locale.ENGLISH);

    private MixynApi api;
    private long userId;
    private LocalDate day;
    private boolean choosing;

    public static void start(Context context, LocalDate day) {
        context.startActivity(new Intent(context, PickOutfitActivity.class).putExtra(EXTRA_DATE, day.toString()));
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_pick_outfit);
        api = ApiClient.get(this);
        userId = new SessionStore(this).getUserId();
        day = LocalDate.parse(getIntent().getStringExtra(EXTRA_DATE));
        ((MixynBackHeader) findViewById(R.id.pick_header)).setTexts(getString(R.string.pick_outfit_title),
                getString(R.string.pick_outfit_subtitle, day.format(SHORT_DAY)));

        OutfitsAdapter adapter = new OutfitsAdapter(this::choose);
        RecyclerView grid = findViewById(R.id.pick_grid);
        grid.setLayoutManager(new GridLayoutManager(this, COLUMNS));
        grid.setAdapter(adapter);
        api.outfits(userId).enqueue(new ApiCallback<>(this) {
            @Override
            protected void onSuccess(@Nullable List<OutfitDto> outfits) {
                if (outfits == null) return;
                adapter.setOutfits(outfits);
                findViewById(R.id.pick_empty).setVisibility(outfits.isEmpty() ? View.VISIBLE : View.GONE);
            }

            @Override
            protected void onError(@Nullable String code, @NonNull String message) {
                Toast.makeText(PickOutfitActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void choose(OutfitDto outfit) {
        if (choosing) return;
        choosing = true;
        api.wearOutfit(userId, day.toString(), Collections.singletonMap("outfitId", outfit.id))
                .enqueue(new ApiCallback<CalendarDayDto>(this) {
                    @Override
                    protected void onSuccess(@Nullable CalendarDayDto saved) {
                        Toast.makeText(PickOutfitActivity.this,
                                getString(R.string.plan_picked_toast, day.format(SHORT_DAY)), Toast.LENGTH_SHORT).show();
                        finish();
                    }

                    @Override
                    protected void onError(@Nullable String code, @NonNull String message) {
                        choosing = false;
                        Toast.makeText(PickOutfitActivity.this, message, Toast.LENGTH_LONG).show();
                    }
                });
    }
}
