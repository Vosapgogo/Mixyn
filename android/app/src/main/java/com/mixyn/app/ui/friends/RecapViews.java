package com.mixyn.app.ui.friends;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.Space;
import android.widget.TextView;

import com.mixyn.app.R;
import com.mixyn.app.api.dto.RecapDto;
import com.mixyn.app.ui.checks.CheckViews;
import com.mixyn.app.ui.components.MixynAvatar;

import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Fills the Recap tab: the podium of last month's three most stylish and its three favourite photos. */
public final class RecapViews {

    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("LLLL", Locale.ENGLISH);
    /** The places as they stand on a podium: the second, the first in the middle, the third. */
    private static final int[] PODIUM = {1, 0, 2};
    private static final int[] HEIGHTS = {
            R.dimen.podium_first_height, R.dimen.podium_second_height, R.dimen.podium_third_height};
    private static final int TOP = 3;

    private RecapViews() {
    }

    public static void show(View tab, RecapDto recap) {
        Context context = tab.getContext();
        String month = YearMonth.parse(recap.month).format(MONTH);
        ((TextView) tab.findViewById(R.id.recap_title)).setText(context.getString(R.string.recap_title, month));
        TextView empty = tab.findViewById(R.id.recap_empty);
        empty.setText(context.getString(R.string.recap_empty, month));
        empty.setVisibility(recap.people.isEmpty() && recap.photos.isEmpty() ? View.VISIBLE : View.GONE);
        tab.findViewById(R.id.recap_people_label).setVisibility(recap.people.isEmpty() ? View.GONE : View.VISIBLE);
        tab.findViewById(R.id.recap_photos_label).setVisibility(recap.photos.isEmpty() ? View.GONE : View.VISIBLE);
        podium(tab.findViewById(R.id.recap_podium), recap);
        photos(tab.findViewById(R.id.recap_photos), recap);
    }

    private static void podium(LinearLayout row, RecapDto recap) {
        Context context = row.getContext();
        row.removeAllViews();
        if (recap.people.isEmpty()) return;
        for (int place : PODIUM) {
            if (place >= recap.people.size()) {
                // An empty step keeps the first place in the middle.
                gap(row, new Space(context));
                continue;
            }
            RecapDto.Place person = recap.people.get(place);
            View step = LayoutInflater.from(context).inflate(R.layout.item_recap_place, row, false);
            if (person.person.avatarUrl != null) {
                ((MixynAvatar) step.findViewById(R.id.place_avatar)).setPhoto(person.person.avatarUrl);
            }
            ((TextView) step.findViewById(R.id.place_name)).setText(name(context, person.me, person.person.name));
            TextView number = step.findViewById(R.id.place_number);
            number.setText(String.valueOf(place + 1));
            TextView stars = step.findViewById(R.id.place_stars);
            stars.setText(context.getString(R.string.check_total, person.stars));
            View block = step.findViewById(R.id.place_step);
            block.setBackgroundResource(place == 0 ? R.drawable.bg_podium_first : R.drawable.bg_podium);
            block.getLayoutParams().height = context.getResources().getDimensionPixelSize(HEIGHTS[place]);
            if (place == 0) {
                number.setTextColor(context.getColor(R.color.on_dark));
                stars.setTextColor(context.getColor(R.color.on_dark));
            }
            gap(row, step);
        }
    }

    private static void photos(LinearLayout row, RecapDto recap) {
        Context context = row.getContext();
        row.removeAllViews();
        if (recap.photos.isEmpty()) return;
        for (int i = 0; i < TOP; i++) {
            if (i >= recap.photos.size()) {
                // Fewer than three keep the width of one card each.
                gap(row, new Space(context));
                continue;
            }
            RecapDto.Photo photo = recap.photos.get(i);
            View card = LayoutInflater.from(context).inflate(R.layout.item_recap_photo, row, false);
            CheckViews.photo(card.findViewById(R.id.recap_photo), photo.checkId);
            ((TextView) card.findViewById(R.id.recap_name)).setText(name(context, photo.me, photo.person.name));
            ((TextView) card.findViewById(R.id.recap_stars))
                    .setText(context.getString(R.string.check_total, photo.stars));
            gap(row, card);
        }
    }

    private static String name(Context context, boolean me, String name) {
        return me ? context.getString(R.string.recap_you) : name;
    }

    /** Adds a column of equal width, with the same gap before every one but the first. */
    private static void gap(LinearLayout row, View column) {
        ViewGroup.LayoutParams given = column.getLayoutParams();
        LinearLayout.LayoutParams params = given instanceof LinearLayout.LayoutParams linear
                ? linear : new LinearLayout.LayoutParams(0, 0, 1);
        if (row.getChildCount() > 0) {
            params.setMarginStart(row.getResources().getDimensionPixelSize(R.dimen.space_xs));
        }
        row.addView(column, params);
    }
}
