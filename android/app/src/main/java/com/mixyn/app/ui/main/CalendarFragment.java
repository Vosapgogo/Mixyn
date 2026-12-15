package com.mixyn.app.ui.main;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.widget.TextViewCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.mixyn.app.R;
import com.mixyn.app.api.ApiCallback;
import com.mixyn.app.api.ApiClient;
import com.mixyn.app.api.dto.CalendarDayDto;
import com.mixyn.app.api.dto.CheckDto;
import com.mixyn.app.api.dto.ForecastDto;
import com.mixyn.app.ui.calendar.PickOutfitActivity;
import com.mixyn.app.ui.canvas.OutfitCanvasActivity;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import android.view.LayoutInflater;
import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import com.mixyn.app.ui.checks.MyCheckActivity;
import com.mixyn.app.api.dto.OutfitDto;
import com.mixyn.app.session.SessionStore;
import com.mixyn.app.ui.components.MixynLogoHeader;
import com.mixyn.app.ui.outfit.OutfitActivity;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Calendar tab: a month of days, each showing the outfit that was worn on it ("Wear it today" on an
 * outfit's card is what puts it there). The arrows go to earlier months and back, never past this month;
 * the calendar icon (or the month's name) opens a picker that jumps to any month of any year.
 * Tapping a day with an outfit opens that outfit's card. A day with an OutfitCHECK shows its last photo
 * instead, and tapping it opens the day's photos.
 */
public class CalendarFragment extends Fragment {

    private static final String STATE_MONTH = "month";
    private static final DateTimeFormatter MONTH_AND_YEAR = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH);
    /** The arrow that can't be used (there is no month after this one) is faded to this. */
    private static final float DISABLED_ALPHA = 0.3f;

    private static final DateTimeFormatter SHEET_DAY = DateTimeFormatter.ofPattern("EEEE, d", Locale.ENGLISH);

    private final Map<String, ForecastDto.Day> forecastDays = new HashMap<>();
    private String forecastCity = "";
    private YearMonth month = YearMonth.now();
    private CalendarAdapter adapter;
    private TextView title;
    private View next;

    public CalendarFragment() {
        super(R.layout.fragment_calendar);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        if (savedInstanceState != null) month = YearMonth.parse(savedInstanceState.getString(STATE_MONTH));
        title = view.findViewById(R.id.calendar_month);
        next = view.findViewById(R.id.calendar_next);
        view.findViewById(R.id.calendar_previous).setOnClickListener(v -> show(month.minusMonths(1)));
        next.setOnClickListener(v -> show(month.plusMonths(1)));

        View.OnClickListener pickMonth = v -> MonthPickerSheet.newInstance(month)
                .show(getChildFragmentManager(), MonthPickerSheet.REQUEST_KEY);
        ((MixynLogoHeader) view.findViewById(R.id.calendar_header)).setOnActionClickListener(pickMonth);
        title.setOnClickListener(pickMonth);
        getChildFragmentManager().setFragmentResultListener(MonthPickerSheet.REQUEST_KEY, getViewLifecycleOwner(),
                (key, result) -> show(YearMonth.parse(result.getString(MonthPickerSheet.RESULT_MONTH))));

        LinearLayout weekdays = view.findViewById(R.id.calendar_weekdays);
        for (String letter : getResources().getStringArray(R.array.weekday_letters)) {
            TextView day = new TextView(requireContext());
            TextViewCompat.setTextAppearance(day, R.style.TextAppearance_Mixyn_Label);
            day.setTextColor(ContextCompat.getColor(requireContext(), R.color.ink_muted));
            day.setGravity(Gravity.CENTER);
            day.setText(letter);
            weekdays.addView(day, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }

        adapter = new CalendarAdapter(outfit -> OutfitActivity.start(requireContext(), outfit),
                day -> startActivity(MyCheckActivity.of(requireContext(), day)), this::openDay);
        RecyclerView grid = view.findViewById(R.id.calendar_grid);
        grid.setLayoutManager(new GridLayoutManager(requireContext(), CalendarAdapter.DAYS_IN_WEEK));
        grid.setAdapter(adapter);
    }

    /** Today or a day to come: what to do with it. */
    private void openDay(LocalDate day, @Nullable OutfitDto outfit) {
        boolean ahead = day.isAfter(LocalDate.now());
        BottomSheetDialog sheet = new BottomSheetDialog(requireContext());
        sheet.setContentView(R.layout.sheet_actions);
        ((TextView) sheet.findViewById(R.id.actions_title)).setText(day.format(SHEET_DAY));
        TextView weather = sheet.findViewById(R.id.actions_subtitle);
        ForecastDto.Day expected = forecastDays.get(day.toString());
        if (expected != null) {
            weather.setText(getString(R.string.calendar_plan_weather, expected.high, expected.low, expected.sky,
                    forecastCity));
            weather.setVisibility(View.VISIBLE);
        }
        action(sheet, R.drawable.ic_plus, getString(R.string.calendar_plan_build), R.color.ink,
                () -> OutfitCanvasActivity.plan(requireContext(), day));
        action(sheet, R.drawable.ic_bookmark, getString(R.string.calendar_plan_pick), R.color.ink,
                () -> PickOutfitActivity.start(requireContext(), day));
        if (outfit != null) {
            action(sheet, R.drawable.ic_eye, getString(R.string.calendar_plan_open), R.color.ink,
                    () -> OutfitActivity.start(requireContext(), outfit));
            action(sheet, R.drawable.ic_delete,
                    getString(ahead ? R.string.calendar_plan_remove : R.string.calendar_day_clear), R.color.remove,
                    () -> clear(day));
        }
        sheet.show();
    }

    private void action(BottomSheetDialog sheet, @DrawableRes int icon, String label, @ColorRes int color,
            Runnable run) {
        LinearLayout rows = sheet.findViewById(R.id.actions_rows);
        TextView row = (TextView) LayoutInflater.from(requireContext()).inflate(R.layout.item_action_row, rows, false);
        row.setText(label);
        row.setTextColor(ContextCompat.getColor(requireContext(), color));
        row.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0);
        row.setCompoundDrawableTintList(ContextCompat.getColorStateList(requireContext(), color));
        row.setOnClickListener(v -> {
            sheet.dismiss();
            run.run();
        });
        rows.addView(row);
    }

    private void clear(LocalDate day) {
        long userId = new SessionStore(requireContext()).getUserId();
        ApiClient.get(requireContext()).clearDay(userId, day.toString())
                .enqueue(new ApiCallback<Void>(requireActivity()) {
                    @Override
                    protected void onSuccess(@Nullable Void nothing) {
                        if (getView() == null) return;
                        Toast.makeText(requireContext(), R.string.calendar_day_cleared, Toast.LENGTH_SHORT).show();
                        show(month);
                    }

                    @Override
                    protected void onError(@Nullable String code, @NonNull String message) {
                        if (getView() == null) return;
                        Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show();
                    }
                });
    }

    /** The week's forecast, for the line under a day's name; the calendar works without it. */
    private void loadForecast() {
        ApiClient.get(requireContext()).forecast().enqueue(new ApiCallback<ForecastDto>(requireActivity()) {
            @Override
            protected void onSuccess(@Nullable ForecastDto forecast) {
                if (forecast == null || forecast.days == null) return;
                forecastCity = forecast.city;
                forecastDays.clear();
                for (ForecastDto.Day day : forecast.days) forecastDays.put(day.date, day);
            }

            @Override
            protected void onError(@Nullable String code, @NonNull String message) {
            }
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        loadForecast();
        show(month); // also picks up an outfit worn, or deleted, a moment ago
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_MONTH, month.toString());
    }

    private void showChecks(YearMonth wanted) {
        ApiClient.get(requireContext()).checks(wanted.atDay(1).toString(), wanted.atEndOfMonth().toString())
                .enqueue(new ApiCallback<>(requireActivity()) {
                    @Override
                    protected void onSuccess(@Nullable List<CheckDto> checks) {
                        if (getView() == null || checks == null || !wanted.equals(month)) return;
                        Map<LocalDate, Long> last = new HashMap<>();
                        for (CheckDto check : checks) last.put(LocalDate.parse(check.takenOn), check.id);
                        adapter.showChecks(last); // oldest first, so the day's last photo stays
                    }

                    @Override
                    protected void onError(@Nullable String code, @NonNull String message) {
                        // The outfits' request reports connection problems.
                    }
                });
    }

    /** Draws the month right away, empty, and fills in the outfits when the backend has answered. */
    private void show(YearMonth wanted) {
        boolean sameMonth = wanted.equals(month);
        month = wanted;
        title.setText(month.format(MONTH_AND_YEAR));
        // The days that can be planned may run into the next month.
        boolean hasNext = month.isBefore(YearMonth.from(LocalDate.now().plusDays(CalendarAdapter.DAYS_AHEAD)));
        next.setEnabled(hasNext);
        next.setAlpha(hasNext ? 1f : DISABLED_ALPHA);
        // Coming back to the same month keeps its outfits on screen until the fresh ones arrive.
        if (!sameMonth || adapter.getItemCount() == 0) {
            adapter.showChecks(new HashMap<>());
            adapter.show(month, new HashMap<>());
        }
        showChecks(wanted);

        long userId = new SessionStore(requireContext()).getUserId();
        ApiClient.get(requireContext())
                .calendar(userId, month.atDay(1).toString(), month.atEndOfMonth().toString())
                .enqueue(new ApiCallback<>(requireActivity()) {
                    @Override
                    protected void onSuccess(@Nullable List<CalendarDayDto> days) {
                        // The answer may come after the user has moved on to another month.
                        if (getView() == null || days == null || !wanted.equals(month)) return;
                        Map<LocalDate, OutfitDto> worn = new HashMap<>();
                        for (CalendarDayDto day : days) worn.put(LocalDate.parse(day.date), day.outfit);
                        adapter.show(wanted, worn);
                    }

                    @Override
                    protected void onError(@Nullable String code, @NonNull String message) {
                        if (getView() == null) return;
                        Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show();
                    }
                });
    }
}
