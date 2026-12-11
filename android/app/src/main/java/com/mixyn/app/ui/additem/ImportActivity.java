package com.mixyn.app.ui.additem;

import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.bumptech.glide.Glide;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.mixyn.app.R;
import com.mixyn.app.api.ApiCallback;
import com.mixyn.app.api.ApiClient;
import com.mixyn.app.api.dto.ImportDto;
import com.mixyn.app.session.SessionStore;
import com.mixyn.app.ui.base.BaseActivity;
import com.mixyn.app.ui.components.PhotoFiles;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Several photos at once: they are uploaded one after another while the backend works through them,
 * with the count of finished ones on screen. When all are through, {@link ImportReviewActivity}
 * shows what was found.
 */
public class ImportActivity extends BaseActivity {

    private static final String EXTRA_PHOTOS = "photos";
    private static final long POLL_MS = 1500;
    /** How many polls in a row may fail before the screen says so. */
    private static final int POLL_FAILURES = 5;

    private final ExecutorService background = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable poll = this::poll;

    private ImageView photo;
    private TextView title;
    private TextView subtitle;
    private LinearProgressIndicator progress;
    private MaterialButton action;

    private List<Uri> photos;
    private long importId = -1;
    /** The next photo to upload, and how many couldn't even be read on the phone. */
    private int next;
    private int unreadable;
    private int processed;
    private int pollFailures;
    private int shown = -1;

    /**
     * The picker lets only the screen that asked read the photos, and only while it is open, so the
     * right to read them is handed on to this screen with the photos (as ClipData).
     */
    public static void start(Context context, List<Uri> photos) {
        Intent intent = new Intent(context, ImportActivity.class)
                .putParcelableArrayListExtra(EXTRA_PHOTOS, new ArrayList<>(photos))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        ClipData clip = ClipData.newRawUri(null, photos.get(0));
        for (int i = 1; i < photos.size(); i++) {
            clip.addItem(new ClipData.Item(photos.get(i)));
        }
        intent.setClipData(clip);
        context.startActivity(intent);
    }

    @Override
    @SuppressWarnings("deprecation") // the typed getter needs API 33
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_item);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        photo = findViewById(R.id.add_item_photo);
        title = findViewById(R.id.add_item_title);
        subtitle = findViewById(R.id.add_item_subtitle);
        progress = findViewById(R.id.add_item_progress);
        action = findViewById(R.id.add_item_action);
        TextView cancel = findViewById(R.id.add_item_cancel);
        cancel.setVisibility(View.VISIBLE);
        cancel.setOnClickListener(v -> cancel());
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                cancel();
            }
        });

        photos = getIntent().getParcelableArrayListExtra(EXTRA_PHOTOS);
        if (photos == null || photos.isEmpty()) {
            finish();
            return;
        }
        // Counting photos, so the bar fills up instead of just running.
        progress.setVisibility(View.INVISIBLE);
        progress.setIndeterminate(false);
        progress.setMax(photos.size());
        progress.setVisibility(View.VISIBLE);
        begin();
    }

    private void begin() {
        showProgress();
        if (importId >= 0) {
            uploadNext();
            return;
        }
        ApiClient.get(this).startImport(new SessionStore(this).getUserId()).enqueue(new ApiCallback<>(this) {
            @Override
            protected void onSuccess(@Nullable ImportDto started) {
                if (started == null) return;
                importId = started.id;
                uploadNext();
                handler.postDelayed(poll, POLL_MS);
            }

            @Override
            protected void onError(@Nullable String code, @NonNull String message) {
                showError(message);
            }
        });
    }

    private void uploadNext() {
        if (next >= photos.size()) return;
        Uri uri = photos.get(next);
        // Reading and shrinking the photo is slow work, so it stays off the main (UI) thread.
        background.execute(() -> {
            byte[] jpeg = PhotoFiles.readClothesAsJpeg(this, uri, AddItemActivity.MAX_UPLOAD_SIDE);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (jpeg == null) {
                    unreadable++;
                    next++;
                    showProgress();
                    uploadNext();
                    return;
                }
                send(jpeg);
            });
        });
    }

    private void send(byte[] jpeg) {
        MultipartBody.Part part = MultipartBody.Part.createFormData("photo", "photo.jpg",
                RequestBody.create(MediaType.parse("image/jpeg"), jpeg));
        ApiClient.get(this).addImportPhoto(importId, part).enqueue(new ApiCallback<>(this) {
            @Override
            protected void onSuccess(@Nullable ImportDto state) {
                next++;
                uploadNext();
            }

            @Override
            protected void onError(@Nullable String code, @NonNull String message) {
                showError(message); // "Try again" goes on from this photo
            }
        });
    }

    private void poll() {
        ApiClient.get(this).getImport(importId).enqueue(new ApiCallback<>(this) {
            @Override
            protected void onSuccess(@Nullable ImportDto state) {
                if (state == null) return;
                pollFailures = 0;
                processed = state.processed;
                if (action.getVisibility() != View.VISIBLE) showProgress();
                if (next >= photos.size() && state.processed >= state.total) {
                    ImportReviewActivity.start(ImportActivity.this, importId, unreadable);
                    finish();
                    return;
                }
                handler.postDelayed(poll, POLL_MS);
            }

            @Override
            protected void onError(@Nullable String code, @NonNull String message) {
                if (++pollFailures == POLL_FAILURES) showError(message);
                else handler.postDelayed(poll, POLL_MS);
            }
        });
    }

    private void showProgress() {
        int done = processed + unreadable;
        // The photo being worked on right now.
        int current = Math.min(done, photos.size() - 1);
        if (current != shown) {
            shown = current;
            Glide.with(this).load(photos.get(current)).into(photo);
        }
        title.setText(R.string.import_processing);
        subtitle.setText(getString(R.string.import_progress, done, photos.size()));
        progress.setProgressCompat(done, true);
        progress.setVisibility(View.VISIBLE);
        action.setVisibility(View.INVISIBLE);
    }

    private void showError(String message) {
        title.setText(R.string.import_error_title);
        subtitle.setText(message);
        progress.setVisibility(View.INVISIBLE);
        action.setText(R.string.add_item_retry);
        action.setVisibility(View.VISIBLE);
        action.setOnClickListener(v -> {
            if (pollFailures >= POLL_FAILURES) {
                pollFailures = 0;
                showProgress();
                handler.postDelayed(poll, POLL_MS);
            } else {
                begin();
            }
        });
    }

    /** Leaving throws the batch out; nothing from it reaches the wardrobe. */
    private void cancel() {
        if (importId >= 0) {
            // Not tied to the screen, which is closing: if this fails, the next batch cleans up.
            ApiClient.get(this).discardImport(importId).enqueue(new Callback<>() {
                @Override
                public void onResponse(@NonNull Call<Void> call, @NonNull Response<Void> response) {
                }

                @Override
                public void onFailure(@NonNull Call<Void> call, @NonNull Throwable t) {
                }
            });
        }
        finish();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(poll);
        background.shutdown();
        super.onDestroy();
    }
}
