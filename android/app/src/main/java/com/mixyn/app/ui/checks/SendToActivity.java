package com.mixyn.app.ui.checks;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButton;
import com.mixyn.app.R;
import com.mixyn.app.api.ApiCallback;
import com.mixyn.app.api.ApiClient;
import com.mixyn.app.api.dto.CheckDto;
import com.mixyn.app.api.dto.FriendsDto;
import com.mixyn.app.api.dto.GroupDto;
import com.mixyn.app.api.dto.PersonDto;
import com.mixyn.app.ui.base.BaseActivity;
import com.mixyn.app.ui.components.MixynBottomBar;
import com.mixyn.app.ui.friends.AddFriendActivity;
import com.mixyn.app.ui.friends.GroupRow;
import com.mixyn.app.ui.friends.PersonRow;
import com.mixyn.app.ui.main.MainActivity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Chooses who gets an OutfitCHECK: the people of the ticked groups and the ticked friends, each once. */
public class SendToActivity extends BaseActivity {

    private static final String EXTRA_ID = "check_id";
    /** Up to this many members are named under a group; a bigger group shows how many there are. */
    private static final int NAMED_MEMBERS = 3;

    private final Set<Long> tickedFriends = new HashSet<>();
    private final Set<Long> tickedGroups = new HashSet<>();
    private final List<GroupDto> groups = new ArrayList<>();
    private MaterialButton send;
    private long checkId;

    public static Intent of(Context context, long checkId) {
        return new Intent(context, SendToActivity.class).putExtra(EXTRA_ID, checkId);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_send_to);
        checkId = getIntent().getLongExtra(EXTRA_ID, 0);
        send = findViewById(R.id.send_button);
        ((TextView) findViewById(R.id.row_header_title)).setText(R.string.check_send_title);
        findViewById(R.id.row_header_back).setOnClickListener(v -> finish());
        send.setOnClickListener(v -> send());
    }

    @Override
    protected void onResume() {
        super.onResume();
        ApiClient.get(this).friends().enqueue(new ApiCallback<>(this) {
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
        groups.clear();
        ViewGroup groupList = findViewById(R.id.send_groups);
        groupList.removeAllViews();
        for (GroupDto group : friends.groups) {
            if (group.memberIds.isEmpty()) continue; // nothing to send to
            groups.add(group);
            View row = GroupRow.add(groupList, group, membersLine(group, friends.friends));
            tick(row, R.id.group_check, tickedGroups, group.id);
        }
        int visibility = groups.isEmpty() ? View.GONE : View.VISIBLE;
        groupList.setVisibility(visibility);
        findViewById(R.id.send_groups_label).setVisibility(visibility);

        ViewGroup friendList = findViewById(R.id.send_friends);
        friendList.removeAllViews();
        for (PersonDto person : friends.friends) {
            View row = PersonRow.add(friendList, person, groupLine(person));
            tick(row, R.id.person_check, tickedFriends, person.id);
        }
        View empty = findViewById(R.id.send_empty);
        empty.setVisibility(friends.friends.isEmpty() ? View.VISIBLE : View.GONE);
        empty.setOnClickListener(v -> startActivity(new Intent(this, AddFriendActivity.class)));
        count();
    }

    private void tick(View row, int boxId, Set<Long> ticked, long id) {
        CheckBox box = row.findViewById(boxId);
        box.setVisibility(View.VISIBLE);
        box.setChecked(ticked.contains(id));
        row.setOnClickListener(v -> {
            box.setChecked(!box.isChecked());
            if (box.isChecked()) ticked.add(id);
            else ticked.remove(id);
            count();
        });
    }

    private String membersLine(GroupDto group, List<PersonDto> friends) {
        int size = group.memberIds.size();
        if (size > NAMED_MEMBERS) return getResources().getQuantityString(R.plurals.group_people, size, size);
        List<String> names = new ArrayList<>();
        for (PersonDto person : friends) {
            if (group.memberIds.contains(person.id)) names.add(person.name);
        }
        return String.join(", ", names);
    }

    /** "in Uni girls" for a friend who is in a group, else their username (null). */
    @Nullable
    private String groupLine(PersonDto person) {
        for (GroupDto group : groups) {
            if (group.memberIds.contains(person.id)) return getString(R.string.check_in_group, group.name);
        }
        return null;
    }

    private Set<Long> recipients() {
        Set<Long> ids = new LinkedHashSet<>(tickedFriends);
        for (GroupDto group : groups) {
            if (tickedGroups.contains(group.id)) ids.addAll(group.memberIds);
        }
        return ids;
    }

    private void count() {
        int people = recipients().size();
        send.setEnabled(people > 0);
        send.setText(people == 0 ? getString(R.string.check_send_none)
                : getResources().getQuantityString(R.plurals.check_send_to, people, people));
    }

    private void send() {
        send.setEnabled(false);
        ApiClient.get(this).sendCheck(checkId, Map.of("friendIds", new ArrayList<>(recipients())))
                .enqueue(new ApiCallback<>(this) {
                    @Override
                    protected void onSuccess(@Nullable CheckDto check) {
                        toast(getString(R.string.check_sent));
                        startActivity(MainActivity.tabIntent(SendToActivity.this, MixynBottomBar.Tab.FRIENDS));
                        finish();
                    }

                    @Override
                    protected void onError(@Nullable String code, @NonNull String message) {
                        count();
                        toast(message);
                    }
                });
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
