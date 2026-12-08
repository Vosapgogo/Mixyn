package com.mixyn.app.ui.friends;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.mixyn.app.BuildConfig;
import com.mixyn.app.R;
import com.mixyn.app.api.ApiCallback;
import com.mixyn.app.api.ApiClient;
import com.mixyn.app.api.MixynApi;
import com.mixyn.app.api.dto.AddFriendDto;
import com.mixyn.app.api.dto.FriendsDto;
import com.mixyn.app.api.dto.PersonDto;
import com.mixyn.app.ui.base.BaseActivity;
import com.mixyn.app.ui.components.MixynTextField;

import java.util.Map;

/** Add a friend: your own code and link, a friend's code, and the requests waiting for your answer. */
public class AddFriendActivity extends BaseActivity {

    private MixynApi api;
    private TextView ownCode;
    private View copy;
    private View share;
    private View add;
    private MixynTextField typed;
    private View requestsLabel;
    private ViewGroup requests;
    @Nullable
    private String code;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_friend);
        api = ApiClient.get(this);
        ownCode = findViewById(R.id.add_friend_code);
        copy = findViewById(R.id.add_friend_copy);
        share = findViewById(R.id.add_friend_share);
        add = findViewById(R.id.add_friend_add);
        typed = findViewById(R.id.add_friend_typed);
        requestsLabel = findViewById(R.id.add_friend_requests_label);
        requests = findViewById(R.id.add_friend_requests);
        typed.getInput().setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);

        copy.setEnabled(false);
        share.setEnabled(false);
        copy.setOnClickListener(v -> copyCode());
        share.setOnClickListener(v -> shareLink());
        add.setOnClickListener(v -> sendRequest());
        load();
    }

    private void load() {
        api.friends().enqueue(new ApiCallback<>(this) {
            @Override
            protected void onSuccess(@Nullable FriendsDto friends) {
                if (friends != null) show(friends);
            }

            @Override
            protected void onError(@Nullable String error, @NonNull String message) {
                toast(message);
            }
        });
    }

    private void show(FriendsDto friends) {
        code = friends.code;
        ownCode.setText(readable(code));
        copy.setEnabled(true);
        share.setEnabled(true);

        requests.removeAllViews();
        for (PersonDto person : friends.requests) {
            View row = PersonRow.add(requests, person, getString(R.string.friends_wants));
            row.setPadding(0, row.getPaddingTop(), 0, row.getPaddingBottom()); // no card here
            View accept = row.findViewById(R.id.person_accept);
            View decline = row.findViewById(R.id.person_decline);
            accept.setVisibility(View.VISIBLE);
            decline.setVisibility(View.VISIBLE);
            accept.setOnClickListener(v -> answer(person, true, row));
            decline.setOnClickListener(v -> answer(person, false, row));
        }
        requestsLabel.setVisibility(friends.requests.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void answer(PersonDto person, boolean yes, View row) {
        row.findViewById(R.id.person_accept).setEnabled(false);
        row.findViewById(R.id.person_decline).setEnabled(false);
        (yes ? api.acceptFriend(person.id) : api.removeFriend(person.id)).enqueue(new ApiCallback<>(this) {
            @Override
            protected void onSuccess(@Nullable Void body) {
                if (yes) toast(getString(R.string.friends_now, person.name));
                load();
            }

            @Override
            protected void onError(@Nullable String error, @NonNull String message) {
                toast(message);
                load();
            }
        });
    }

    private void sendRequest() {
        String value = typed.getValue().trim();
        if (value.isEmpty()) {
            typed.setError(getString(R.string.error_friend_code_required));
            return;
        }
        typed.setError(null);
        add.setEnabled(false);
        api.requestFriend(Map.of("code", value)).enqueue(new ApiCallback<>(this) {
            @Override
            protected void onSuccess(@Nullable AddFriendDto result) {
                add.setEnabled(true);
                if (result == null) return;
                typed.setValue("");
                toast(getString(result.friends ? R.string.friends_now : R.string.friends_request_sent,
                        result.person.name));
                load();
            }

            @Override
            protected void onError(@Nullable String error, @NonNull String message) {
                add.setEnabled(true);
                typed.setError(message);
            }
        });
    }

    private void copyCode() {
        getSystemService(ClipboardManager.class).setPrimaryClip(
                ClipData.newPlainText(getString(R.string.friends_your_code), readable(code)));
        // Android 13 and later show their own "copied" note.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) toast(getString(R.string.friends_copied));
    }

    /** The link leads to the server's page, which opens the app on this code. */
    private void shareLink() {
        String text = getString(R.string.friends_share_text, BuildConfig.API_BASE_URL + "i/" + code);
        startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, text), null));
    }

    /** "K7MX4Q9PDR" → "K7MX4-Q9PDR". */
    private static String readable(String code) {
        return code.length() != 10 ? code : code.substring(0, 5) + "-" + code.substring(5);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
