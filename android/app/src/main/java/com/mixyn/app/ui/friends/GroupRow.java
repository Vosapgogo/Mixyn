package com.mixyn.app.ui.friends;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import com.bumptech.glide.Glide;
import com.mixyn.app.R;
import com.mixyn.app.api.ApiClient;
import com.mixyn.app.api.dto.GroupDto;

import java.util.Locale;

/** One group in a list: its picture (or first letter), name and a line under it. */
public final class GroupRow {

    private GroupRow() {
    }

    /** Adds a row for the group to the list. */
    public static View add(ViewGroup list, GroupDto group, String line) {
        View row = LayoutInflater.from(list.getContext()).inflate(R.layout.item_group, list, false);
        // The first character may be two Java chars (an emoji), so cut by code points.
        String letter = group.name.substring(0, group.name.offsetByCodePoints(0, 1));
        ((TextView) row.findViewById(R.id.group_letter)).setText(letter.toUpperCase(Locale.getDefault()));
        ((TextView) row.findViewById(R.id.group_name)).setText(group.name);
        ((TextView) row.findViewById(R.id.group_line)).setText(line);
        if (group.avatarUrl != null) {
            ImageView photo = row.findViewById(R.id.group_photo);
            photo.setVisibility(View.VISIBLE);
            Glide.with(photo).load(ApiClient.imageUrl(group.avatarUrl)).circleCrop().into(photo);
        }
        list.addView(row);
        return row;
    }
}
