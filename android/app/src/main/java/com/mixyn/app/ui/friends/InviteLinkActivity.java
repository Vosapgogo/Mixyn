package com.mixyn.app.ui.friends;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

import androidx.annotation.Nullable;

import com.mixyn.app.session.InviteStore;
import com.mixyn.app.ui.splash.SplashActivity;

/**
 * Receives an invitation link (the server's /i/CODE, or mixyn://invite/CODE), keeps the code and starts the app afresh; the wardrobe
 * adds the friend once someone is logged in. It has a task of its own: a screen of the app's task would not
 * be started again for a link opened a second time.
 */
public class InviteLinkActivity extends Activity {

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Uri link = getIntent().getData();
        if (link != null && link.getLastPathSegment() != null) {
            new InviteStore(this).save(link.getLastPathSegment());
        }
        startActivity(new Intent(this, SplashActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }
}
