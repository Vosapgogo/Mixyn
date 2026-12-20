package com.mixyn.app.ui.auth;

import android.app.Activity;
import android.os.CancellationSignal;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.GetCredentialCancellationException;
import androidx.credentials.exceptions.GetCredentialException;

import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;
import com.mixyn.app.BuildConfig;
import com.mixyn.app.R;

/** Opens Google's account chooser and hands back the token that proves who signed in. */
final class GoogleSignIn {

    interface Result {
        void onToken(@NonNull String idToken, @NonNull String email);

        /** @param message what to tell the user, or null when they just closed the chooser */
        void onFailed(String message);
    }

    private GoogleSignIn() {
    }

    static void start(Activity activity, Result result) {
        GetCredentialRequest request = new GetCredentialRequest.Builder()
                .addCredentialOption(new GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_CLIENT_ID).build())
                .build();
        CredentialManager.create(activity).getCredentialAsync(activity, request, new CancellationSignal(),
                ContextCompat.getMainExecutor(activity), new CredentialManagerCallback<>() {
                    @Override
                    public void onResult(GetCredentialResponse response) {
                        if (response.getCredential() instanceof CustomCredential custom
                                && GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(custom.getType())) {
                            GoogleIdTokenCredential google = GoogleIdTokenCredential.createFrom(custom.getData());
                            result.onToken(google.getIdToken(), google.getId());
                        } else {
                            result.onFailed(activity.getString(R.string.error_google_failed));
                        }
                    }

                    @Override
                    public void onError(@NonNull GetCredentialException e) {
                        result.onFailed(e instanceof GetCredentialCancellationException
                                ? null : activity.getString(R.string.error_google_failed));
                    }
                });
    }
}
