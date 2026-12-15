package com.mixyn.app.ui.main;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.mixyn.app.R;
import com.mixyn.app.api.ApiClient;
import com.mixyn.app.api.dto.OutfitDto;
import com.mixyn.app.ui.checks.CheckViews;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The cells of one month, seven to a row, weeks starting on Monday. The first and the last week are
 * filled up with the days of the months around it, so the month is always a full rectangle; those days
 * are shown on beige, without outfits, and can't be tapped. The weeks share the height of the grid
 * between them: the whole month is on screen, whether it has four weeks, five or six.
 */
public class CalendarAdapter extends RecyclerView.Adapter<CalendarAdapter.Holder> {

    public static final int DAYS_IN_WEEK = 7;
    private static final DateTimeFormatter SPOKEN_DAY = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH);

    public interface OnOutfitClick {
        void onClick(OutfitDto outfit);
    }

    /** A day that can be planned: today and the six after it. The outfit is the one on it, or null. */
    public interface OnPlanClick {
        void onClick(LocalDate day, @Nullable OutfitDto outfit);
    }

    /** How many days after today can still be planned: as far as the forecast reaches. */
    public static final int DAYS_AHEAD = 6;
    private static final float PLANNED_ALPHA = 0.55f;

    /** One cell per day, from the Monday of the month's first week to the Sunday of its last. */
    private final List<LocalDate> cells = new ArrayList<>();
    private YearMonth month = YearMonth.now();
    /** The outfit worn on a day, for the days that have one. */
    private Map<LocalDate, OutfitDto> worn = new HashMap<>();
    /** The last OutfitCHECK of a day: it is shown instead of the outfit. */
    private Map<LocalDate, Long> checks = new HashMap<>();
    private final OnOutfitClick onOutfitClick;
    private final Consumer<LocalDate> onCheckClick;
    private final OnPlanClick onPlanClick;
    @Nullable
    private RecyclerView grid;

    public CalendarAdapter(OnOutfitClick onOutfitClick, Consumer<LocalDate> onCheckClick, OnPlanClick onPlanClick) {
        this.onOutfitClick = onOutfitClick;
        this.onCheckClick = onCheckClick;
        this.onPlanClick = onPlanClick;
    }

    @Override
    public void onAttachedToRecyclerView(@NonNull RecyclerView recyclerView) {
        grid = recyclerView;
    }

    @Override
    public void onDetachedFromRecyclerView(@NonNull RecyclerView recyclerView) {
        grid = null;
    }

    /** The grid's height split between the weeks of the month, but never less than the minimum. */
    private int cellHeight(View cell) {
        int minimum = cell.getResources().getDimensionPixelSize(R.dimen.calendar_day_min_height);
        int weeks = cells.size() / DAYS_IN_WEEK;
        return grid == null || weeks == 0 ? minimum : Math.max(minimum, grid.getHeight() / weeks);
    }

    public void showChecks(Map<LocalDate, Long> checksInMonth) {
        checks = checksInMonth;
        notifyDataSetChanged();
    }

    public void show(YearMonth shown, Map<LocalDate, OutfitDto> wornInMonth) {
        month = shown;
        cells.clear();
        LocalDate first = month.atDay(1);
        LocalDate day = first.minusDays(first.getDayOfWeek().getValue() - 1); // back to Monday (1)
        while (cells.size() % DAYS_IN_WEEK != 0 || !day.isAfter(month.atEndOfMonth())) {
            cells.add(day);
            day = day.plusDays(1);
        }
        worn = wornInMonth;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_calendar_day, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        LocalDate day = cells.get(position);
        boolean inMonth = YearMonth.from(day).equals(month);
        LocalDate today = LocalDate.now();
        ViewGroup.LayoutParams size = holder.cell.getLayoutParams();
        size.height = cellHeight(holder.cell);
        holder.cell.setLayoutParams(size);

        boolean planned = inMonth && day.isAfter(today) && worn.get(day) != null;
        holder.cell.setBackgroundResource(!inMonth ? R.drawable.bg_calendar_outside
                : day.equals(today) ? R.drawable.bg_calendar_today
                : planned ? R.drawable.bg_calendar_plan : R.drawable.bg_calendar_day);
        holder.outfit.setAlpha(planned ? PLANNED_ALPHA : 1f);
        holder.number.setText(String.valueOf(day.getDayOfMonth()));
        // Days of another month and days that haven't come yet are quieter; today stands out.
        int numberColor = !inMonth || day.isAfter(today) ? R.color.ink_muted
                : day.equals(today) ? R.color.olive : R.color.ink;
        holder.number.setTextColor(ContextCompat.getColor(holder.number.getContext(), numberColor));

        Long check = inMonth ? checks.get(day) : null;
        holder.checkMark.setVisibility(check == null ? View.GONE : View.VISIBLE);
        // Today and the days ahead can be planned (a day with an OutfitCHECK photo still opens that).
        boolean plannable = inMonth && !day.isBefore(today) && !day.isAfter(today.plusDays(DAYS_AHEAD));
        holder.plus.setVisibility(plannable && check == null && worn.get(day) == null ? View.VISIBLE : View.GONE);
        if (plannable && check == null) {
            bindOutfit(holder, day, worn.get(day));
            holder.cell.setClickable(true);
            holder.cell.setOnClickListener(v -> onPlanClick.onClick(day, worn.get(day)));
            holder.cell.setContentDescription(holder.cell.getContext().getString(
                    worn.get(day) == null ? R.string.calendar_day_free : R.string.calendar_day_planned,
                    day.format(SPOKEN_DAY)));
            return;
        }
        holder.cell.setContentDescription(null);
        if (check == null) {
            bindOutfit(holder, day, inMonth ? worn.get(day) : null);
            return;
        }
        CheckViews.cutout(holder.outfit, check);
        holder.outfit.setContentDescription(holder.outfit.getContext()
                .getString(R.string.calendar_day_check, day.format(SPOKEN_DAY)));
        holder.cell.setOnClickListener(v -> onCheckClick.accept(day));
    }

    private void bindOutfit(Holder holder, LocalDate day, @Nullable OutfitDto outfit) {
        if (outfit == null) {
            Glide.with(holder.outfit).clear(holder.outfit);
            holder.outfit.setContentDescription(null);
            holder.cell.setOnClickListener(null);
            holder.cell.setClickable(false);
            return;
        }
        Glide.with(holder.outfit).load(ApiClient.imageUrl(outfit.imageUrl)).into(holder.outfit);
        holder.outfit.setContentDescription(holder.outfit.getContext()
                .getString(R.string.calendar_day_outfit, day.format(SPOKEN_DAY)));
        holder.cell.setOnClickListener(v -> onOutfitClick.onClick(outfit));
    }

    @Override
    public int getItemCount() {
        return cells.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final View cell;
        final TextView number;
        final ImageView outfit;
        final View checkMark;
        final View plus;

        Holder(View view) {
            super(view);
            cell = view.findViewById(R.id.day_cell);
            number = view.findViewById(R.id.day_number);
            outfit = view.findViewById(R.id.day_outfit);
            checkMark = view.findViewById(R.id.day_check_mark);
            plus = view.findViewById(R.id.day_plus);
        }
    }
}
