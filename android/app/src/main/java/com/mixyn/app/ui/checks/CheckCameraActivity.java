package com.mixyn.app.ui.checks;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;
import com.mixyn.app.R;
import com.mixyn.app.api.ApiCallback;
import com.mixyn.app.api.ApiClient;
import com.mixyn.app.api.dto.CheckDto;
import com.mixyn.app.ui.base.BaseActivity;
import com.mixyn.app.ui.components.PhotoFiles;

import java.io.File;
import java.time.LocalDate;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;

/**
 * OutfitCHECK camera. Prop the phone up, pick 3 or 10 seconds, step back; or choose a photo from the
 * gallery. The photo goes to the server, which keeps it for friends and puts a cut-out of the person into
 * the calendar.
 */
public class CheckCameraActivity extends BaseActivity {

    private static final int MAX_SIDE = 1600;
    private static final String PREFS = "mixyn_camera";
    private static final String PREF_TIMER = "timer";

    private final ExecutorService background = Executors.newSingleThreadExecutor();
    private PreviewView preview;
    private TextView countdown;
    private View shutter;
    private View flash;
    private View busy;
    private ImageCapture capture;
    private ProcessCameraProvider provider;
    private CountDownTimer running;
    private boolean front = true; // you see yourself while stepping back
    private boolean flashOn;
    private int seconds;

    private final ActivityResultLauncher<String> askCamera =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) startCamera();
                else findViewById(R.id.camera_denied).setVisibility(View.VISIBLE);
            });

    private final ActivityResultLauncher<PickVisualMediaRequest> gallery =
            registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri != null) upload(uri, null);
            });

    public static void start(Context context) {
        context.startActivity(new Intent(context, CheckCameraActivity.class));
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_check_camera);
        preview = findViewById(R.id.camera_preview);
        countdown = findViewById(R.id.camera_countdown);
        shutter = findViewById(R.id.camera_shutter);
        flash = findViewById(R.id.camera_flash);
        busy = findViewById(R.id.camera_busy);

        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        chooseTimer(prefs.getInt(PREF_TIMER, 3));
        findViewById(R.id.camera_timer_off).setOnClickListener(v -> chooseTimer(0));
        findViewById(R.id.camera_timer_3).setOnClickListener(v -> chooseTimer(3));
        findViewById(R.id.camera_timer_10).setOnClickListener(v -> chooseTimer(10));
        findViewById(R.id.camera_close).setOnClickListener(v -> finish());
        findViewById(R.id.camera_gallery).setOnClickListener(v -> {
            stopCountdown();
            gallery.launch(new PickVisualMediaRequest.Builder()
                    .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                    .build());
        });
        findViewById(R.id.camera_flip).setOnClickListener(v -> {
            stopCountdown();
            front = !front;
            bindCamera();
        });
        flash.setOnClickListener(v -> {
            flashOn = !flashOn;
            showFlash();
        });
        shutter.setOnClickListener(v -> {
            if (running != null) stopCountdown(); // a second tap calls it off
            else if (seconds == 0) takePhoto();
            else startCountdown();
        });

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else if (savedInstanceState == null) {
            askCamera.launch(Manifest.permission.CAMERA);
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        stopCountdown();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        background.shutdown();
    }

    private void chooseTimer(int chosen) {
        seconds = chosen;
        findViewById(R.id.camera_timer_off).setSelected(chosen == 0);
        findViewById(R.id.camera_timer_3).setSelected(chosen == 3);
        findViewById(R.id.camera_timer_10).setSelected(chosen == 10);
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putInt(PREF_TIMER, chosen).apply();
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                provider = future.get();
                bindCamera();
            } catch (ExecutionException | InterruptedException e) {
                toast(getString(R.string.check_photo_failed));
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void bindCamera() {
        if (provider == null || isDestroyed()) return;
        try {
            CameraSelector wanted = front ? CameraSelector.DEFAULT_FRONT_CAMERA : CameraSelector.DEFAULT_BACK_CAMERA;
            if (!provider.hasCamera(wanted)) {
                front = !front;
                wanted = front ? CameraSelector.DEFAULT_FRONT_CAMERA : CameraSelector.DEFAULT_BACK_CAMERA;
            }
            Preview view = new Preview.Builder().build();
            view.setSurfaceProvider(preview.getSurfaceProvider());
            capture = new ImageCapture.Builder().build();
            provider.unbindAll();
            boolean hasFlash = provider.bindToLifecycle(this, wanted, view, capture).getCameraInfo().hasFlashUnit();
            flash.setVisibility(hasFlash ? View.VISIBLE : View.INVISIBLE);
            showFlash();
            shutter.setEnabled(true);
        } catch (Exception e) { // a phone without a usable camera: the gallery still works
            capture = null;
            shutter.setEnabled(false);
            toast(getString(R.string.check_photo_failed));
        }
    }

    private void showFlash() {
        flash.setSelected(flashOn);
        flash.setAlpha(flashOn ? 1f : 0.5f);
        if (capture != null) {
            capture.setFlashMode(flashOn ? ImageCapture.FLASH_MODE_ON : ImageCapture.FLASH_MODE_OFF);
        }
    }

    private void startCountdown() {
        running = new CountDownTimer(seconds * 1000L, 200) {
            @Override
            public void onTick(long left) {
                String number = String.valueOf((left + 999) / 1000);
                if (!number.contentEquals(countdown.getText())) countdown.setText(number);
            }

            @Override
            public void onFinish() {
                stopCountdown();
                takePhoto();
            }
        }.start();
    }

    private void stopCountdown() {
        if (running != null) running.cancel();
        running = null;
        countdown.setText(null);
    }

    private void takePhoto() {
        if (capture == null) return;
        shutter.setEnabled(false);
        File file = new File(getCacheDir(), "check.jpg");
        capture.takePicture(new ImageCapture.OutputFileOptions.Builder(file).build(),
                ContextCompat.getMainExecutor(this), new ImageCapture.OnImageSavedCallback() {
                    @Override
                    public void onImageSaved(@NonNull ImageCapture.OutputFileResults results) {
                        upload(Uri.fromFile(file), file);
                    }

                    @Override
                    public void onError(@NonNull ImageCaptureException error) {
                        shutter.setEnabled(true);
                        toast(getString(R.string.check_photo_failed));
                    }
                });
    }

    /** @param temporary the camera's own file, deleted once read; null for a gallery photo */
    private void upload(Uri photo, @Nullable File temporary) {
        busy.setVisibility(View.VISIBLE);
        background.execute(() -> {
            byte[] jpeg = PhotoFiles.readAsJpeg(getApplicationContext(), photo, MAX_SIDE);
            // The AI that recognizes the clothes gets its own copy, with the face covered; none if that fails.
            byte[] covered = PhotoFiles.readClothesAsJpeg(getApplicationContext(), photo, MAX_SIDE);
            if (temporary != null) temporary.delete();
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                if (jpeg == null) {
                    failed(getString(R.string.check_photo_failed));
                    return;
                }
                MultipartBody.Part part = MultipartBody.Part.createFormData("photo", "check.jpg",
                        RequestBody.create(MediaType.parse("image/jpeg"), jpeg));
                ApiClient.get(this).createCheck(part, LocalDate.now().toString())
                        .enqueue(new ApiCallback<>(this) {
                            @Override
                            protected void onSuccess(@Nullable CheckDto check) {
                                if (check == null) return;
                                recognize(check.id, covered);
                            }

                            @Override
                            protected void onError(@Nullable String code, @NonNull String message) {
                                failed(message);
                            }
                        });
            });
        });
    }

    /** Sends the covered copy for recognition, then opens the card; the card works without it too. */
    private void recognize(long checkId, @Nullable byte[] covered) {
        if (covered == null) {
            open(checkId);
            return;
        }
        MultipartBody.Part part = MultipartBody.Part.createFormData("photo", "check.jpg",
                RequestBody.create(MediaType.parse("image/jpeg"), covered));
        ApiClient.get(this).recognizeCheck(checkId, part).enqueue(new ApiCallback<>(this) {
            @Override
            protected void onSuccess(@Nullable CheckDto check) {
                open(checkId);
            }

            @Override
            protected void onError(@Nullable String code, @NonNull String message) {
                open(checkId);
            }
        });
    }

    private void open(long checkId) {
        startActivity(CheckActivity.of(this, checkId));
        finish();
    }

    private void failed(String message) {
        busy.setVisibility(View.GONE);
        shutter.setEnabled(capture != null);
        toast(message);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}
