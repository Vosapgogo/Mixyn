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
import com.google.android.material.tabs.TabLayout;
import com.mixyn.app.R;
import com.mixyn.app.api.ApiCallback;
import com.mixyn.app.api.ApiClient;
import com.mixyn.app.api.dto.FriendsDto;
import com.mixyn.app.api.dto.GroupDto;
import com.mixyn.app.api.dto.PersonDto;
import com.mixyn.app.api.dto.RecapDto;
import com.mixyn.app.api.dto.ReceivedCheckDto;
import com.mixyn.app.ui.checks.ReceivedCards;
import com.mixyn.app.ui.components.MixynLogoHeader;
import com.mixyn.app.ui.friends.AddFriendActivity;
import com.mixyn.app.ui.friends.GroupActivity;
import com.mixyn.app.ui.friends.GroupRow;
import com.mixyn.app.ui.friends.PersonRow;
import com.mixyn.app.ui.friends.RecapViews;

import java.util.List;

/**
 * Friends tab: Today (what friends sent in the last day, to rate), Recap (last month's best) and My people
 * (groups and friends).
 * The + opens "Add a friend", with a dot while requests wait.
 */
public class FriendsFragment extends Fragment {

    private static final String STATE_TAB = "tab";
    private static final int TAB_TODAY = 0;
    private static final int TAB_RECAP = 1;
    private static final int TAB_PEOPLE = 2;

    private int tab = TAB_TODAY;
    @Nullable
    private Boolean hasFriends; // unknown until the server has answered

    public FriendsFragment() {
        super(R.layout.fragment_friends);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        View.OnClickListener openAdd = v -> startActivity(new Intent(requireContext(), AddFriendActivity.class));
        ((MixynLogoHeader) view.findViewById(R.id.friends_header)).setOnActionClickListener(openAdd);
        view.findViewById(R.id.friends_add).setOnClickListener(openAdd);
        if (savedInstanceState != null) tab = savedInstanceState.getInt(STATE_TAB);
        hasFriends = null;
        TabLayout tabs = view.findViewById(R.id.friends_tabs);
        tabs.addTab(tabs.newTab().setText(R.string.friends_tab_today), tab == TAB_TODAY);
        tabs.addTab(tabs.newTab().setText(R.string.friends_tab_recap), tab == TAB_RECAP);
        tabs.addTab(tabs.newTab().setText(R.string.friends_tab_people), tab == TAB_PEOPLE);
        tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab selected) {
                tab = selected.getPosition();
                showTab();
            }

            @Override
            public void onTabUnselected(TabLayout.Tab unselected) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab reselected) {
            }
        });
        view.findViewById(R.id.friends_new_group)
                .setOnClickListener(v -> startActivity(GroupActivity.newGroup(requireContext())));
    }

    @Override
    public void onResume() {
        super.onResume();
        load();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_TAB, tab);
    }

    private void showTab() {
        View view = getView();
        if (view == null || hasFriends == null) return;
        view.findViewById(R.id.friends_empty).setVisibility(hasFriends ? View.GONE : View.VISIBLE);
        view.findViewById(R.id.friends_today)
                .setVisibility(hasFriends && tab == TAB_TODAY ? View.VISIBLE : View.GONE);
        view.findViewById(R.id.friends_recap)
                .setVisibility(hasFriends && tab == TAB_RECAP ? View.VISIBLE : View.GONE);
        view.findViewById(R.id.friends_content)
                .setVisibility(hasFriends && tab == TAB_PEOPLE ? View.VISIBLE : View.GONE);
    }

    private void loadFeed() {
        ApiClient.get(requireContext()).receivedChecks().enqueue(new ApiCallback<>(requireActivity()) {
            @Override
            protected void onSuccess(@Nullable List<ReceivedCheckDto> checks) {
                View view = getView();
                if (checks == null || view == null) return;
                view.findViewById(R.id.friends_today_empty)
                        .setVisibility(checks.isEmpty() ? View.VISIBLE : View.GONE);
                Runnable mark = () -> {
                    if (getActivity() instanceof MainActivity main) main.showUnrated(checks);
                };
                ReceivedCards.show(requireActivity(), view.findViewById(R.id.friends_feed), checks, mark);
                mark.run();
            }

            @Override
            protected void onError(@Nullable String code, @NonNull String message) {
                if (getContext() != null) Toast.makeText(getContext(), message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void loadRecap() {
        ApiClient.get(requireContext()).recap().enqueue(new ApiCallback<>(requireActivity()) {
            @Override
            protected void onSuccess(@Nullable RecapDto recap) {
                View view = getView();
                if (recap != null && view != null) RecapViews.show(view.findViewById(R.id.friends_recap), recap);
            }

            @Override
            protected void onError(@Nullable String code, @NonNull String message) {
                // The feed, asked at the same moment, already says what is wrong.
            }
        });
    }

    /** Also called after an invitation link has added someone. */
    void load() {
        loadFeed();
        loadRecap();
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

        hasFriends = !friends.friends.isEmpty();
        showTab();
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
