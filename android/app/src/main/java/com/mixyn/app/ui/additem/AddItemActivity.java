package com.mixyn.app.ui.additem;

import android.content.Context;
import java.io.File;
import androidx.core.content.FileProvider;
import androidx.core.content.ContextCompat;
import android.content.pm.PackageManager;
import android.content.ActivityNotFoundException;
import android.Manifest;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.TextUtils;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.bumptech.glide.Glide;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.mixyn.app.R;
import com.mixyn.app.api.ApiCallback;
import com.mixyn.app.api.ApiClient;
import com.mixyn.app.api.dto.ColorDto;
import com.mixyn.app.api.dto.ItemDto;
import com.mixyn.app.session.SessionStore;
import com.mixyn.app.ui.base.BaseActivity;
import com.mixyn.app.ui.components.PhotoFiles;
import com.mixyn.app.ui.components.Categories;
import com.mixyn.app.ui.components.ColorText;
import com.mixyn.app.ui.item.ItemDetailActivity;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;

/**
 * Add clothes: take or pick a photo → upload → the backend removes the background and
 * tags it → "Background removed · 1/1 completed" → View item. Errors offer Try again.
 * Several photos at once go to {@link ImportActivity} instead, and so does one photo that turns out to
 * show several pieces or an outfit on a person. The camera is the phone's own: after
 * each shot the screen offers "Take another" or "Done".
 * A screen that sends the user here for one missing piece (the outfit canvas) gets it back as the
 * result as soon as it is added, without the "View item" step.
 */
public class AddItemActivity extends BaseActivity {

    /** Long side of the uploaded photo: plenty for a clean cutout, and far smaller than a camera original. */
    static final int MAX_UPLOAD_SIDE = 1600;

    private final ExecutorService background = Executors.newSingleThreadExecutor();
    private ImageView photo;
    private TextView title;
    private TextView subtitle;
    private LinearProgressIndicator progress;
    private MaterialButton action;
    private TextView cancel;
    @Nullable
    private Uri pickedUri;

    public static final String RESULT_ITEM_ID = "itemId";
    private static final String EXTRA_FOR_RESULT = "forResult";
    private static final String EXTRA_CAMERA = "camera";
    private static final String STATE_SHOTS = "shots";
    private static final String STATE_PENDING = "pending";
    /** Where camera shots are kept until they are uploaded (see res/xml/file_paths.xml). */
    private static final String SHOTS_DIR = "shots";

    /** The camera shots taken so far, and the file the camera app is writing right now. */
    private ArrayList<Uri> shots = new ArrayList<>();
    @Nullable
    private Uri pendingShot;

    /** How many photos can be added in one go (the backend's limit). */
    private static final int PICKER_MAX = 20;

    private final ActivityResultLauncher<PickVisualMediaRequest> picker =
            registerForActivityResult(new ActivityResultContracts.PickMultipleVisualMedia(PICKER_MAX), uris -> {
                if (uris.isEmpty()) {
                    // Closed the gallery without choosing: leave, unless a message with buttons is on screen.
                    if (action.getVisibility() != View.VISIBLE) finish();
                    return;
                }
                if (uris.stream().anyMatch(this::isVideo)) { // the canvas's picker offers photos only
                    if (uris.size() > 1) {
                        showMixed();
                    } else {
                        VideoFramesActivity.start(this, uris.get(0));
                        finish();
                    }
                    return;
                }
                if (uris.size() > 1) {
                    if (getIntent().getBooleanExtra(EXTRA_FOR_RESULT, false)) {
                        showOnePhotoLimit(); // the canvas asked for one missing piece
                    } else {
                        ImportActivity.start(this, uris);
                        finish();
                    }
                    return;
                }
                pickedUri = uris.get(0);
                upload(pickedUri);
            });

    private final ActivityResultLauncher<Uri> camera =
            registerForActivityResult(new ActivityResultContracts.TakePicture(), taken -> {
                if (taken && pendingShot != null) shots.add(pendingShot);
                pendingShot = null;
                if (shots.isEmpty()) {
                    if (action.getVisibility() != View.VISIBLE) finish(); // left the camera without a shot
                } else if (getIntent().getBooleanExtra(EXTRA_FOR_RESULT, false)) {
                    finishSeries(); // the canvas asked for one missing piece
                } else {
                    showSeries();
                }
            });

    private final ActivityResultLauncher<String> askCamera =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) openCamera();
                else showCameraDenied();
            });

    /** Opens the camera or the gallery, as chosen on {@link AddSourceSheet}. */
    public static void start(Context context, boolean camera) {
        context.startActivity(new Intent(context, AddItemActivity.class).putExtra(EXTRA_CAMERA, camera));
    }

    /**
     * For startActivityForResult: once a piece is added the screen closes with RESULT_OK and the new
     * item's id in RESULT_ITEM_ID. Leaving without adding anything is RESULT_CANCELED.
     */
    public static Intent forResult(Context context, boolean camera) {
        return new Intent(context, AddItemActivity.class)
                .putExtra(EXTRA_FOR_RESULT, true)
                .putExtra(EXTRA_CAMERA, camera);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_item);
        photo = findViewById(R.id.add_item_photo);
        title = findViewById(R.id.add_item_title);
        subtitle = findViewById(R.id.add_item_subtitle);
        progress = findViewById(R.id.add_item_progress);
        action = findViewById(R.id.add_item_action);
        cancel = findViewById(R.id.add_item_cancel);
        cancel.setOnClickListener(v -> finish());
        if (savedInstanceState == null) {
            if (getIntent().getBooleanExtra(EXTRA_CAMERA, false)) {
                clearShots();
                openCamera();
            } else {
                openPicker();
            }
            return;
        }
        // The camera app may have pushed this screen out of memory: pick up the shots where they were.
        ArrayList<String> saved = savedInstanceState.getStringArrayList(STATE_SHOTS);
        if (saved != null) {
            for (String shot : saved) shots.add(Uri.parse(shot));
        }
        String pending = savedInstanceState.getString(STATE_PENDING);
        pendingShot = pending == null ? null : Uri.parse(pending);
        if (!shots.isEmpty() && pendingShot == null) showSeries();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        ArrayList<String> saved = new ArrayList<>();
        for (Uri shot : shots) saved.add(shot.toString());
        outState.putStringArrayList(STATE_SHOTS, saved);
        outState.putString(STATE_PENDING, pendingShot == null ? null : pendingShot.toString());
    }

    // ----- The camera -----

    private void openCamera() {
        // Because the app declares CAMERA, even the phone's own camera app needs it granted.
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            askCamera.launch(Manifest.permission.CAMERA);
            return;
        }
        File folder = new File(getCacheDir(), SHOTS_DIR);
        if (!folder.isDirectory() && !folder.mkdirs()) {
            showError(getString(R.string.error_photo_unreadable));
            return;
        }
        File file = new File(folder, "shot-" + System.currentTimeMillis() + ".jpg");
        pendingShot = FileProvider.getUriForFile(this, getPackageName() + ".files", file);
        try {
            camera.launch(pendingShot);
        } catch (ActivityNotFoundException e) {
            pendingShot = null;
            showCameraDenied();
        }
    }

    /** Shots left from an earlier go. */
    private void clearShots() {
        File[] old = new File(getCacheDir(), SHOTS_DIR).listFiles();
        if (old == null) return;
        for (File file : old) file.delete();
    }

    /** The last shot, how many there are, and "Done" or "Take another". */
    private void showSeries() {
        boolean full = shots.size() >= PICKER_MAX;
        Glide.with(this).load(shots.get(shots.size() - 1)).into(photo);
        title.setText(getResources().getQuantityString(R.plurals.add_series_count, shots.size(), shots.size()));
        title.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0);
        subtitle.setText(full ? R.string.add_series_full : R.string.add_series_hint);
        progress.setVisibility(View.INVISIBLE);
        action.setText(R.string.add_series_done);
        action.setVisibility(View.VISIBLE);
        action.setOnClickListener(v -> finishSeries());
        cancel.setText(R.string.add_series_more);
        cancel.setVisibility(full ? View.INVISIBLE : View.VISIBLE);
        cancel.setOnClickListener(v -> openCamera());
    }

    /** One shot is added like a single gallery photo, several go through the import. */
    private void finishSeries() {
        if (shots.size() > 1) {
            ImportActivity.start(this, shots);
            finish();
        } else {
            pickedUri = shots.get(0);
            shots.clear();
            upload(pickedUri);
        }
    }

    private void showCameraDenied() {
        title.setText(R.string.add_item_camera_title);
        title.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0);
        subtitle.setText(R.string.add_item_camera_body);
        progress.setVisibility(View.INVISIBLE);
        action.setText(R.string.add_item_use_gallery);
        action.setVisibility(View.VISIBLE);
        action.setOnClickListener(v -> openPicker());
        showCancel();
    }

    private void showCancel() {
        cancel.setText(R.string.add_item_cancel);
        cancel.setOnClickListener(v -> finish());
        cancel.setVisibility(View.VISIBLE);
    }

    /** "Choose another photo" after a rejected one: from wherever the first one came. */
    private void pickAgain() {
        if (getIntent().getBooleanExtra(EXTRA_CAMERA, false)) openCamera();
        else openPicker();
    }

    private void openPicker() {
        // The canvas waits for one piece back, which a video can't promise.
        picker.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(getIntent().getBooleanExtra(EXTRA_FOR_RESULT, false)
                        ? ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE
                        : ActivityResultContracts.PickVisualMedia.ImageAndVideo.INSTANCE)
                .build());
    }

    private boolean isVideo(Uri uri) {
        String type = getContentResolver().getType(uri);
        return type != null && type.startsWith("video/");
    }

    /** A video was picked together with something else. */
    private void showMixed() {
        pickedUri = null;
        photo.setImageDrawable(null);
        title.setText(R.string.add_item_error_title);
        title.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0);
        subtitle.setText(R.string.video_alone);
        progress.setVisibility(View.INVISIBLE);
        action.setText(R.string.add_item_choose_another);
        action.setVisibility(View.VISIBLE);
        action.setOnClickListener(v -> openPicker());
        showCancel();
    }

    private void upload(Uri uri) {
        showProcessing(uri);
        // Reading and shrinking the photo is slow work, so it stays off the main (UI) thread.
        background.execute(() -> {
            byte[] jpeg = PhotoFiles.readClothesAsJpeg(this, uri, MAX_UPLOAD_SIDE);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (jpeg == null) {
                    showError(getString(R.string.error_photo_unreadable));
                    return;
                }
                MultipartBody.Part part = MultipartBody.Part.createFormData("photo", "photo.jpg",
                        RequestBody.create(MediaType.parse("image/jpeg"), jpeg));
                long userId = new SessionStore(this).getUserId();
                ApiClient.get(this).uploadItem(userId, part).enqueue(new ApiCallback<>(this) {
                    @Override
                    protected void onSuccess(@Nullable ItemDto item) {
                        if (item == null) return;
                        if (getIntent().getBooleanExtra(EXTRA_FOR_RESULT, false)) {
                            setResult(RESULT_OK, new Intent().putExtra(RESULT_ITEM_ID, item.id));
                            finish();
                        } else {
                            showDone(item);
                        }
                    }

                    @Override
                    protected void onError(@Nullable String code, @NonNull String message) {
                        boolean several = "several_pieces".equals(code);
                        if (several && !getIntent().getBooleanExtra(EXTRA_FOR_RESULT, false)) {
                            // Several pieces or an outfit on a person: the import splits the photo.
                            ImportActivity.start(AddItemActivity.this, List.of(uri));
                            finish();
                        } else if (several || "not_single_item".equals(code)) {
                            showNotSingleItem(message); // the canvas wants one piece, or it isn't clothing
                        } else {
                            showError(message);
                        }
                    }
                });
            });
        });
    }

    // ----- The three states of the screen -----

    private void showProcessing(Uri uri) {
        Glide.with(this).load(uri).into(photo);
        title.setText(R.string.add_item_processing);
        title.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0);
        subtitle.setText(R.string.add_item_processing_hint);
        progress.setVisibility(View.VISIBLE);
        progress.setIndeterminate(true);
        action.setVisibility(View.INVISIBLE);
        cancel.setVisibility(View.INVISIBLE);
    }

    private void showDone(ItemDto item) {
        Glide.with(this).load(ApiClient.imageUrl(item.imageUrl)).into(photo);
        title.setText(R.string.add_item_done);
        title.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_check, 0, 0, 0);
        CharSequence detected = TextUtils.expandTemplate(getString(R.string.add_item_detected, "^1", "^2"),
                item.typeLabel != null ? item.typeLabel : getString(Categories.label(item.category)),
                colorNames(item));
        subtitle.setText(TextUtils.concat(getString(R.string.add_item_done_count), "\n", detected));
        progress.setIndeterminate(false);
        progress.setProgressCompat(100, true);
        action.setText(R.string.add_item_view);
        action.setVisibility(View.VISIBLE);
        action.setOnClickListener(v -> {
            ItemDetailActivity.start(this, item);
            finish(); // Back from the item card lands in the closet
        });
        cancel.setVisibility(View.INVISIBLE);
    }

    /** The user ticked several photos: nothing is uploaded, and they are asked to choose just one. */
    private CharSequence colorNames(ItemDto item) {
        if (item.colors == null || item.colors.isEmpty()) return getString(R.string.color_unknown);
        SpannableStringBuilder names = new SpannableStringBuilder();
        for (ColorDto color : item.colors) {
            if (names.length() > 0) names.append(getString(R.string.tags_joined_separator));
            ColorText.append(this, names, color.hex, color.label);
        }
        return names;
    }

    private void showOnePhotoLimit() {
        pickedUri = null;
        photo.setImageDrawable(null);
        title.setText(R.string.add_item_limit_title);
        title.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0);
        subtitle.setText(R.string.add_item_limit_body);
        progress.setVisibility(View.INVISIBLE);
        action.setText(R.string.add_item_choose_one);
        action.setVisibility(View.VISIBLE);
        action.setOnClickListener(v -> openPicker());
        showCancel();
    }

    /** The AI saw a person, several items or no clothing: retrying the same photo won't help. */
    private void showNotSingleItem(String message) {
        pickedUri = null;
        title.setText(R.string.add_item_not_single_title);
        title.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0);
        subtitle.setText(message);
        progress.setVisibility(View.INVISIBLE);
        action.setText(R.string.add_item_choose_another);
        action.setVisibility(View.VISIBLE);
        action.setOnClickListener(v -> pickAgain());
        showCancel();
    }

    private void showError(String message) {
        title.setText(R.string.add_item_error_title);
        title.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0);
        // The backend's reason, unless it only repeats the title.
        subtitle.setText(message.equals(getString(R.string.add_item_error_title)) ? "" : message);
        progress.setVisibility(View.INVISIBLE);
        action.setText(R.string.add_item_retry);
        action.setVisibility(View.VISIBLE);
        action.setOnClickListener(v -> {
            if (pickedUri != null) upload(pickedUri);
            else pickAgain();
        });
        showCancel();
    }

    @Override
    protected void onDestroy() {
        background.shutdown();
        super.onDestroy();
    }
}
