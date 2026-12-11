package com.mixyn.app.ui.friends;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.TextView;
import android.widget.ImageView;
import android.widget.Toast;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.ActivityResultLauncher;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.bumptech.glide.Glide;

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
import com.mixyn.app.ui.components.PhotoFiles;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import okhttp3.RequestBody;
import okhttp3.MultipartBody;
import okhttp3.MediaType;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

/** A new group, or one being changed: its picture, its name and which friends are in it. */
public class GroupActivity extends BaseActivity {

    private static final String EXTRA_ID = "group_id";
    private static final String STATE_MEMBERS = "members";
    private static final String STATE_PICKED = "picked";
    private static final int PHOTO_UPLOAD_SIDE = 1024;
    private static final long NEW_GROUP = 0;

    private MixynApi api;
    private MixynTextField name;
    private ViewGroup list;
    private View save;
    private View delete;
    private long groupId;
    private final Set<Long> members = new HashSet<>();
    private boolean restored;
    /** The picture chosen on this visit; sent with Save. */
    @Nullable
    private Uri picked;

    private final ExecutorService background = Executors.newSingleThreadExecutor();

    private final ActivityResultLauncher<PickVisualMediaRequest> picker =
            registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri == null) return;
                picked = uri;
                showPhoto(uri);
            });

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
            ((MixynBackHeader) findViewById(R.id.group_header)).setTexts(getString(R.string.group_edit),
                    getString(R.string.group_subtitle));
            ((TextView) save).setText(R.string.action_save_changes);
        }
        long[] kept = savedInstanceState == null ? null : savedInstanceState.getLongArray(STATE_MEMBERS);
        if (kept != null) {
            restored = true;
            for (long id : kept) members.add(id);
        }
        findViewById(R.id.group_change_photo).setOnClickListener(v -> picker.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                .build()));
        String chosen = savedInstanceState == null ? null : savedInstanceState.getString(STATE_PICKED);
        if (chosen != null) {
            picked = Uri.parse(chosen);
            showPhoto(picked);
        }
        save.setOnClickListener(v -> save());
        delete.setOnClickListener(v -> confirmDelete());
        load();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (picked != null) outState.putString(STATE_PICKED, picked.toString());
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
            String first = group.name.substring(0, group.name.offsetByCodePoints(0, 1));
            ((TextView) findViewById(R.id.group_letter)).setText(first.toUpperCase(Locale.getDefault()));
            findViewById(R.id.group_icon).setVisibility(View.GONE); // the letter stands in now
            if (picked == null && group.avatarUrl != null) showPhoto(ApiClient.imageUrl(group.avatarUrl));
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
                        if (picked == null || group == null) {
                            finish();
                            return;
                        }
                        groupId = group.id; // a second Save, after a failed picture, must not make a second group
                        uploadPhoto();
                    }

                    @Override
                    protected void onError(@Nullable String code, @NonNull String message) {
                        save.setEnabled(true);
                        toast(message);
                    }
                });
    }

    private void showPhoto(Object source) {
        ImageView photo = findViewById(R.id.group_photo);
        photo.setVisibility(View.VISIBLE);
        findViewById(R.id.group_icon).setVisibility(View.GONE);
        Glide.with(this).load(source).circleCrop().into(photo);
    }

    private void uploadPhoto() {
        Uri uri = picked;
        // Reading and shrinking the photo is slow work, so it stays off the main (UI) thread.
        background.execute(() -> {
            byte[] jpeg = PhotoFiles.readAsJpeg(this, uri, PHOTO_UPLOAD_SIDE);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (jpeg == null) {
                    save.setEnabled(true);
                    toast(getString(R.string.error_photo_unreadable));
                    return;
                }
                MultipartBody.Part part = MultipartBody.Part.createFormData("photo", "photo.jpg",
                        RequestBody.create(MediaType.parse("image/jpeg"), jpeg));
                api.uploadGroupPhoto(groupId, part).enqueue(new ApiCallback<>(this) {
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
            });
        });
    }

    @Override
    protected void onDestroy() {
        background.shutdown();
        super.onDestroy();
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
