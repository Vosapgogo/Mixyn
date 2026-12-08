package com.mixyn.app.ui.main;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.mixyn.app.R;
import com.mixyn.app.api.ApiCallback;
import com.mixyn.app.api.ApiClient;
import com.mixyn.app.api.dto.FriendsDto;
import com.mixyn.app.api.dto.GroupDto;
import com.mixyn.app.api.dto.PersonDto;
import com.mixyn.app.ui.components.MixynLogoHeader;
import com.mixyn.app.ui.friends.AddFriendActivity;
import com.mixyn.app.ui.friends.GroupActivity;
import com.mixyn.app.ui.friends.GroupRow;
import com.mixyn.app.ui.friends.PersonRow;

/** Friends tab: the user's friends; the + opens "Add a friend", with a dot while requests wait. */
public class FriendsFragment extends Fragment {

    public FriendsFragment() {
        super(R.layout.fragment_friends);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        View.OnClickListener openAdd = v -> startActivity(new Intent(requireContext(), AddFriendActivity.class));
        ((MixynLogoHeader) view.findViewById(R.id.friends_header)).setOnActionClickListener(openAdd);
        view.findViewById(R.id.friends_add).setOnClickListener(openAdd);
        view.findViewById(R.id.friends_new_group)
                .setOnClickListener(v -> startActivity(GroupActivity.newGroup(requireContext())));
    }

    @Override
    public void onResume() {
        super.onResume();
        load();
    }

    /** Also called after an invitation link has added someone. */
    void load() {
        ApiClient.get(requireContext()).friends().enqueue(new ApiCallback<>(requireActivity()) {
            @Override
            protected void onSuccess(@Nullable FriendsDto friends) {
                if (friends != null && getView() != null) show(friends);
            }

            @Override
            protected void onError(@Nullable String code, @NonNull String message) {
                if (getContext() != null) Toast.makeText(getContext(), message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void show(FriendsDto friends) {
        View view = requireView();
        ((MixynLogoHeader) view.findViewById(R.id.friends_header)).setActionDot(!friends.requests.isEmpty());
        ((MainActivity) requireActivity()).showFriendRequests(!friends.requests.isEmpty());

        boolean empty = friends.friends.isEmpty();
        view.findViewById(R.id.friends_empty).setVisibility(empty ? View.VISIBLE : View.GONE);
        view.findViewById(R.id.friends_content).setVisibility(empty ? View.GONE : View.VISIBLE);
        ViewGroup groups = view.findViewById(R.id.friends_groups);
        groups.removeAllViews();
        groups.setVisibility(friends.groups.isEmpty() ? View.GONE : View.VISIBLE);
        for (GroupDto group : friends.groups) {
            int size = group.memberIds.size();
            View row = GroupRow.add(groups, group, getResources().getQuantityString(R.plurals.group_people, size, size));
            row.findViewById(R.id.group_more).setVisibility(View.VISIBLE);
            row.setOnClickListener(v -> startActivity(GroupActivity.edit(requireContext(), group.id)));
        }

        ViewGroup list = view.findViewById(R.id.friends_list);
        list.removeAllViews();
        for (PersonDto person : friends.friends) {
            View row = PersonRow.add(list, person, null);
            row.findViewById(R.id.person_more).setVisibility(View.VISIBLE);
            row.setOnClickListener(v -> confirmRemove(person));
        }
    }

    private void confirmRemove(PersonDto person) {
        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(person.name)
                .setMessage(R.string.friends_remove_message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.friends_remove, (d, which) -> remove(person))
                .create();
        dialog.show();
    }

    private void remove(PersonDto person) {
        ApiClient.get(requireContext()).removeFriend(person.id).enqueue(new ApiCallback<>(requireActivity()) {
            @Override
            protected void onSuccess(@Nullable Void body) {
                if (getView() != null) load();
            }

            @Override
            protected void onError(@Nullable String code, @NonNull String message) {
                if (getContext() != null) Toast.makeText(getContext(), message, Toast.LENGTH_SHORT).show();
            }
        });
    }
}
