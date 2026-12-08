package com.mixyn.app.ui.friends;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.mixyn.app.R;
import com.mixyn.app.api.ApiCallback;
import com.mixyn.app.api.ApiClient;
import com.mixyn.app.api.MixynApi;
import com.mixyn.app.api.dto.FriendsDto;
import com.mixyn.app.api.dto.GroupDto;
import com.mixyn.app.api.dto.PersonDto;
import com.mixyn.app.ui.base.BaseActivity;
import com.mixyn.app.ui.components.MixynBackHeader;
import com.mixyn.app.ui.components.MixynTextField;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** A new group, or one being changed: its name and which friends are in it. */
public class GroupActivity extends BaseActivity {

    private static final String EXTRA_ID = "group_id";
    private static final String STATE_MEMBERS = "members";
    private static final long NEW_GROUP = 0;

    private MixynApi api;
    private MixynTextField name;
    private ViewGroup list;
    private View save;
    private View delete;
    private long groupId;
    private final Set<Long> members = new HashSet<>();
    private boolean restored;

    public static Intent newGroup(Context context) {
        return new Intent(context, GroupActivity.class);
    }

    public static Intent edit(Context context, long groupId) {
        return new Intent(context, GroupActivity.class).putExtra(EXTRA_ID, groupId);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_group);
        api = ApiClient.get(this);
        groupId = getIntent().getLongExtra(EXTRA_ID, NEW_GROUP);
        name = findViewById(R.id.group_name_field);
        list = findViewById(R.id.group_friends);
        save = findViewById(R.id.group_save);
        delete = findViewById(R.id.group_delete);
        if (groupId != NEW_GROUP) {
            ((MixynBackHeader) findViewById(R.id.group_header)).setTexts(getString(R.string.group_edit), null);
        }
        long[] kept = savedInstanceState == null ? null : savedInstanceState.getLongArray(STATE_MEMBERS);
        if (kept != null) {
            restored = true;
            for (long id : kept) members.add(id);
        }
        save.setOnClickListener(v -> save());
        delete.setOnClickListener(v -> confirmDelete());
        load();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (!save.isEnabled()) return; // the friends aren't here yet: there is nothing chosen to keep
        outState.putLongArray(STATE_MEMBERS, members.stream().mapToLong(Long::longValue).toArray());
    }

    private void load() {
        api.friends().enqueue(new ApiCallback<>(this) {
            @Override
            protected void onSuccess(@Nullable FriendsDto friends) {
                if (friends != null) show(friends);
            }

            @Override
            protected void onError(@Nullable String code, @NonNull String message) {
                toast(message);
            }
        });
    }

    private void show(FriendsDto friends) {
        if (groupId != NEW_GROUP) {
            GroupDto group = null;
            for (GroupDto candidate : friends.groups) if (candidate.id == groupId) group = candidate;
            if (group == null) {
                finish(); // deleted somewhere else
                return;
            }
            if (!restored) {
                name.setValue(group.name);
                members.addAll(group.memberIds);
            }
            delete.setVisibility(View.VISIBLE);
        }
        list.removeAllViews();
        for (PersonDto person : friends.friends) {
            View row = PersonRow.add(list, person, null);
            CheckBox check = row.findViewById(R.id.person_check);
            check.setVisibility(View.VISIBLE);
            check.setChecked(members.contains(person.id));
            row.setOnClickListener(v -> {
                check.setChecked(!check.isChecked());
                if (check.isChecked()) members.add(person.id);
                else members.remove(person.id);
            });
        }
        save.setEnabled(true);
    }

    private void save() {
        String typed = name.getValue();
        if (typed.isEmpty()) {
            name.setError(getString(R.string.group_name_missing));
            return;
        }
        save.setEnabled(false);
        Map<String, Object> body = Map.of("name", typed, "memberIds", new ArrayList<>(members));
        (groupId == NEW_GROUP ? api.createGroup(body) : api.changeGroup(groupId, body))
                .enqueue(new ApiCallback<>(this) {
                    @Override
                    protected void onSuccess(@Nullable GroupDto group) {
                        finish();
                    }

                    @Override
                    protected void onError(@Nullable String code, @NonNull String message) {
                        save.setEnabled(true);
                        toast(message);
                    }
                });
    }

    private void confirmDelete() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.group_delete)
                .setMessage(R.string.group_delete_message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.group_delete, (dialog, which) -> api.deleteGroup(groupId)
                        .enqueue(new ApiCallback<>(this) {
                            @Override
                            protected void onSuccess(@Nullable Void body) {
                                finish();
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
