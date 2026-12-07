package com.mixyn.app.ui.profile;

import android.os.Bundle;

import androidx.annotation.Nullable;

import com.mixyn.app.R;
import com.mixyn.app.ui.base.BaseActivity;
import com.mixyn.app.ui.main.ProfileFragment;

/** The profile, opened by the photo in the header of Home and Friends. */
public class ProfileActivity extends BaseActivity {

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile);
        if (savedInstanceState == null) {
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.profile_container, new ProfileFragment())
                    .commit();
        }
    }
}
