package com.mixyn.app.ui.main;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.mixyn.app.R;
import com.mixyn.app.api.ApiCallback;
import com.mixyn.app.api.ApiClient;
import com.mixyn.app.api.dto.AddFriendDto;
import com.mixyn.app.api.dto.FriendsDto;
import com.mixyn.app.api.dto.ReceivedCheckDto;
import com.mixyn.app.session.InviteStore;
import com.mixyn.app.session.SessionStore;
import com.mixyn.app.ui.additem.AddSourceSheet;
import com.mixyn.app.ui.base.BaseActivity;
import com.mixyn.app.ui.components.MixynBottomBar;
import com.mixyn.app.ui.stylist.StylistChatActivity;

import java.util.List;
import java.util.Map;

/** Hosts the tabs: Home (wardrobe), Calendar and Friends. Stylist opens the stylist chat over them. */
public class MainActivity extends BaseActivity implements MixynBottomBar.Listener {

    private static final String EXTRA_ADD_CLOTHES = "addClothes";
    private static final String EXTRA_TAB = "tab";
    private static final String EXTRA_OUTFITS = "outfits";

    private MixynBottomBar bottomBar;
    private boolean requestsWaiting;
    private boolean photosUnrated;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        bottomBar = findViewById(R.id.main_bottom_bar);
        bottomBar.setListener(this);
        if (savedInstanceState == null) show(new WardrobeFragment(), MixynBottomBar.Tab.HOME);
        openRequestedTab(getIntent());
        if (savedInstanceState == null && getIntent().getBooleanExtra(EXTRA_ADD_CLOTHES, false)) {
            AddSourceSheet.show(getSupportFragmentManager());
        }
    }

    /** The wardrobe with the Add clothes choice already open (a new account's first visit). */
    public static Intent addingClothes(Context context) {
        return new Intent(context, MainActivity.class).putExtra(EXTRA_ADD_CLOTHES, true);
    }

    /** Other screens with a bottom bar jump here with the tab they want. */
    public static Intent tabIntent(Context context, MixynBottomBar.Tab tab) {
        return new Intent(context, MainActivity.class)
                .putExtra(EXTRA_TAB, tab.name())
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
    }

    /** Home, opened on its Outfits tab: where the user lands after saving an outfit. */
    public static Intent outfitsIntent(Context context) {
        return tabIntent(context, MixynBottomBar.Tab.HOME).putExtra(EXTRA_OUTFITS, true);
    }

    @Override
    protected void onResume() {
        super.onResume();
        addInvitingFriend();
    }

    /** After an invitation link, now that someone is logged in: that friend is added. */
    private void addInvitingFriend() {
        InviteStore invite = new InviteStore(this);
        String code = invite.get();
        if (code == null || !new SessionStore(this).isLoggedIn()) {
            checkFriendRequests();
            return;
        }
        invite.clear();
        ApiClient.get(this).acceptInvite(Map.of("code", code)).enqueue(new ApiCallback<>(this) {
            @Override
            protected void onSuccess(@Nullable AddFriendDto result) {
                if (result == null) return;
                toast(getString(R.string.friends_now, result.person.name));
                if (getSupportFragmentManager().findFragmentById(R.id.main_container) instanceof FriendsFragment open) {
                    open.load();
                } else {
                    onTabClick(MixynBottomBar.Tab.FRIENDS);
                }
            }

            @Override
            protected void onError(@Nullable String error, @NonNull String message) {
                if (error == null) invite.save(code); // no connection: try again next time
                toast(message);
            }
        });
    }

    /** The dot on the Friends tab while someone waits for an answer. */
    private void checkFriendRequests() {
        ApiClient.get(this).receivedChecks().enqueue(new ApiCallback<>(this) {
            @Override
            protected void onSuccess(@Nullable List<ReceivedCheckDto> checks) {
                if (checks != null) showUnrated(checks);
            }

            @Override
            protected void onError(@Nullable String code, @NonNull String message) {
                // A hint only, like the requests below.
            }
        });
        ApiClient.get(this).friends().enqueue(new ApiCallback<>(this) {
            @Override
            protected void onSuccess(@Nullable FriendsDto friends) {
                if (friends != null) showFriendRequests(!friends.requests.isEmpty());
            }

            @Override
            protected void onError(@Nullable String code, @NonNull String message) {
                // The dot is only a hint; the screens report connection problems themselves.
            }
        });
    }

    void showFriendRequests(boolean waiting) {
        requestsWaiting = waiting;
        bottomBar.setFriendsDot(requestsWaiting || photosUnrated);
    }

    /** The dot also stays while a friend's photo waits for your stars. */
    void showUnrated(List<ReceivedCheckDto> checks) {
        photosUnrated = checks.stream().anyMatch(check -> check.myStars == 0 && check.canRate);
        bottomBar.setFriendsDot(requestsWaiting || photosUnrated);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onNewIntent(@NonNull Intent intent) {
        super.onNewIntent(intent);
        openRequestedTab(intent);
    }

    private void openRequestedTab(Intent intent) {
        String tab = intent.getStringExtra(EXTRA_TAB);
        if (tab == null) return;
        boolean outfits = intent.getBooleanExtra(EXTRA_OUTFITS, false);
        intent.removeExtra(EXTRA_TAB);
        intent.removeExtra(EXTRA_OUTFITS);
        if (outfits) show(WardrobeFragment.onOutfits(), MixynBottomBar.Tab.HOME);
        else onTabClick(MixynBottomBar.Tab.valueOf(tab));
    }

    @Override
    protected boolean drawsBehindNavigationBar() {
        return true;
    }

    @Override
    public void onTabClick(MixynBottomBar.Tab tab) {
        switch (tab) {
            case HOME -> show(new WardrobeFragment(), tab);
            case CALENDAR -> show(new CalendarFragment(), tab);
            case FRIENDS -> show(new FriendsFragment(), tab);
            case STYLIST -> StylistChatActivity.start(this);
        }
    }

    @Override
    public void onAddClick() {
        new AddMenuSheet().show(getSupportFragmentManager(), "add_menu");
    }

    private void show(Fragment fragment, MixynBottomBar.Tab tab) {
        getSupportFragmentManager().beginTransaction().replace(R.id.main_container, fragment).commit();
        bottomBar.setSelectedTab(tab);
    }
}
