package com.mixyn.app.ui.friends;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.mixyn.app.R;
import com.mixyn.app.api.dto.PersonDto;
import com.mixyn.app.ui.components.MixynAvatar;

/** One person in a list: photo, name, a line under it, and whatever the list puts at the end. */
public final class PersonRow {

    private PersonRow() {
    }

    /** Adds a row for the person to the list; the line under the name is their @username unless given. */
    public static View add(ViewGroup list, PersonDto person, String line) {
        View row = LayoutInflater.from(list.getContext()).inflate(R.layout.item_person, list, false);
        if (person.avatarUrl != null) {
            ((MixynAvatar) row.findViewById(R.id.person_avatar)).setPhoto(person.avatarUrl);
        }
        ((TextView) row.findViewById(R.id.person_name)).setText(person.name);
        String under = line != null ? line : person.username == null ? null : "@" + person.username;
        TextView second = row.findViewById(R.id.person_line);
        second.setText(under);
        second.setVisibility(under == null ? View.GONE : View.VISIBLE);
        list.addView(row);
        return row;
    }
}
