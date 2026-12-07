package com.mixyn.app.ui.components;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.util.AttributeSet;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatImageView;
import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;

import com.bumptech.glide.Glide;
import com.mixyn.app.R;
import com.mixyn.app.api.ApiCallback;
import com.mixyn.app.api.ApiClient;
import com.mixyn.app.api.dto.UserDto;
import com.mixyn.app.session.SessionStore;

/** The user's round photo; without one, a person icon on a faint circle. */
public class MixynAvatar extends AppCompatImageView {

    public MixynAvatar(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setScaleType(ScaleType.FIT_CENTER);
        setPhoto(null);
    }

    public void setPhoto(@Nullable String url) {
        if (url == null) {
            Glide.with(this).clear(this);
            setBackgroundResource(R.drawable.bg_avatar);
            setImageResource(R.drawable.ic_profile);
            ImageViewCompat.setImageTintList(this,
                    ColorStateList.valueOf(ContextCompat.getColor(getContext(), R.color.ink)));
            return;
        }
        setBackground(null);
        ImageViewCompat.setImageTintList(this, null);
        setPadding(0, 0, 0, 0);
        Glide.with(this).load(ApiClient.imageUrl(url)).circleCrop().into(this);
    }

    /** The photo the phone remembers at once, then the one the account has now. */
    public void showMine(Activity activity) {
        SessionStore session = new SessionStore(activity);
        if (session.getAvatarUrl() != null) setPhoto(session.getAvatarUrl());
        ApiClient.get(activity).me().enqueue(new ApiCallback<>(activity) {
            @Override
            protected void onSuccess(@Nullable UserDto user) {
                if (user == null || !isAttachedToWindow()) return;
                session.update(user);
                if (user.avatarUrl != null) setPhoto(user.avatarUrl);
            }

            @Override
            protected void onError(@Nullable String code, @NonNull String message) {
                // The icon, or the remembered photo, stays.
            }
        });
    }
}
