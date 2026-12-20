package com.mixyn.app.ui.auth;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.CheckBox;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButton;
import com.mixyn.app.R;
import com.mixyn.app.api.ApiCallback;
import com.mixyn.app.api.ApiClient;
import com.mixyn.app.api.MixynApi;
import com.mixyn.app.api.dto.AuthResponse;
import com.mixyn.app.api.dto.GoogleRequest;
import com.mixyn.app.session.SessionStore;
import com.mixyn.app.ui.base.BaseActivity;
import com.mixyn.app.ui.components.CityPicker;
import com.mixyn.app.ui.components.MixynBackHeader;
import com.mixyn.app.ui.components.MixynTextField;
import com.mixyn.app.ui.main.MainActivity;

/**
 * The step after Continue with Google when the server needs more: a new person gives a city and confirms 18+,
 * and someone whose email already has a Mixyn account types that account's password once to connect Google.
 */
public class GoogleContinueActivity extends BaseActivity {

    public enum Step { DETAILS, PASSWORD }

    private static final String EXTRA_STEP = "step";
    private static final String EXTRA_TOKEN = "token";
    private static final String EXTRA_EMAIL = "email";

    private Step step;
    private String idToken;
    private MixynApi api;
    private MixynTextField city;
    private MixynTextField password;
    private CheckBox adult;
    private TextView error;
    private MaterialButton submit;
    private ProgressBar progress;
    @Nullable
    private CityPicker cityPicker;

    public static void start(Activity from, Step step, String idToken, String email) {
        from.startActivity(new Intent(from, GoogleContinueActivity.class)
                .putExtra(EXTRA_STEP, step.name()).putExtra(EXTRA_TOKEN, idToken).putExtra(EXTRA_EMAIL, email));
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_google_continue);
        api = ApiClient.get(this);
        step = Step.valueOf(getIntent().getStringExtra(EXTRA_STEP));
        idToken = getIntent().getStringExtra(EXTRA_TOKEN);
        String email = getIntent().getStringExtra(EXTRA_EMAIL);

        city = findViewById(R.id.gc_city);
        password = findViewById(R.id.gc_password);
        adult = findViewById(R.id.gc_adult);
        error = findViewById(R.id.gc_error);
        submit = findViewById(R.id.gc_submit);
        progress = findViewById(R.id.gc_progress);

        boolean details = step == Step.DETAILS;
        ((MixynBackHeader) findViewById(R.id.gc_header)).setTexts(getString(
                details ? R.string.google_details_title : R.string.google_connect_title), null);
        ((TextView) findViewById(R.id.gc_note)).setText(getString(
                details ? R.string.google_details_note : R.string.google_connect_note, email));
        city.setVisibility(details ? View.VISIBLE : View.GONE);
        adult.setVisibility(details ? View.VISIBLE : View.GONE);
        password.setVisibility(details ? View.GONE : View.VISIBLE);
        if (details) cityPicker = new CityPicker(this, city);
        submit.setText(details ? R.string.action_create_account : R.string.google_connect_action);
        submit.setOnClickListener(v -> submit());
    }

    private void submit() {
        showError(null);
        GoogleRequest request = new GoogleRequest(idToken);
        if (step == Step.DETAILS) {
            boolean picked = cityPicker != null && cityPicker.getSelected() != null;
            city.setError(picked ? null : getString(R.string.error_city_required));
            if (!picked) return;
            if (!adult.isChecked()) {
                showError(getString(R.string.error_adult_required));
                return;
            }
            request.withCity(cityPicker.getSelected(), true);
        } else {
            boolean empty = password.getValue().isEmpty();
            password.setError(empty ? getString(R.string.error_password_required) : null);
            if (empty) return;
            request.withPassword(password.getValue());
        }
        setLoading(true);
        api.google(request).enqueue(new ApiCallback<>(this) {
            @Override
            protected void onSuccess(@Nullable AuthResponse auth) {
                setLoading(false);
                if (auth == null) return;
                new SessionStore(GoogleContinueActivity.this).save(auth);
                startActivity(new Intent(GoogleContinueActivity.this,
                        step == Step.DETAILS ? AccountCreatedActivity.class : MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            }

            @Override
            protected void onError(@Nullable String code, @NonNull String message) {
                setLoading(false);
                showError("invalid_credentials".equals(code) ? getString(R.string.error_invalid_password) : message);
            }
        });
    }

    private void showError(@Nullable String message) {
        error.setText(message);
        error.setVisibility(message == null ? View.GONE : View.VISIBLE);
    }

    private void setLoading(boolean loading) {
        submit.setEnabled(!loading);
        submit.setText(loading ? "" : getString(step == Step.DETAILS
                ? R.string.action_create_account : R.string.google_connect_action));
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
    }

    @Override
    protected void onDestroy() {
        if (cityPicker != null) cityPicker.release();
        super.onDestroy();
    }
}
