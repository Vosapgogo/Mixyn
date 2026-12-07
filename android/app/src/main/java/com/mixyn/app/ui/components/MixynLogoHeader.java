package com.mixyn.app.ui.components;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.TypedArray;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.mixyn.app.R;
import com.mixyn.app.ui.profile.ProfileActivity;

/**
 * Header for top-level tabs: serif title + up to two icon actions (the second one sits before the main
 * one). The main action can show a small dot, for "something is switched on here". Home and Friends also
 * end with the user's photo, which opens the profile. Only the texts and icons change per screen.
 */
public class MixynLogoHeader extends LinearLayout {

    private final TextView title;
    private final ImageButton action;
    private final ImageButton secondAction;
    private final View badge;
    private final MixynAvatar avatar;

    public MixynLogoHeader(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        LayoutInflater.from(context).inflate(R.layout.view_logo_header, this, true);
        title = findViewById(R.id.header_title);
        action = findViewById(R.id.header_action);
        secondAction = findViewById(R.id.header_second_action);
        badge = findViewById(R.id.header_badge);
        avatar = findViewById(R.id.header_avatar);

        TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.MixynLogoHeader);
        title.setText(a.getString(R.styleable.MixynLogoHeader_headerTitle));
        Drawable icon = a.getDrawable(R.styleable.MixynLogoHeader_actionIcon);
        if (icon != null) {
            action.setImageDrawable(icon);
            action.setContentDescription(a.getString(R.styleable.MixynLogoHeader_actionDescription));
            findViewById(R.id.header_action_holder).setVisibility(VISIBLE);
        }
        Drawable secondIcon = a.getDrawable(R.styleable.MixynLogoHeader_secondActionIcon);
        if (secondIcon != null) {
            secondAction.setImageDrawable(secondIcon);
            secondAction.setContentDescription(a.getString(R.styleable.MixynLogoHeader_secondActionDescription));
            secondAction.setVisibility(VISIBLE);
        }
        if (a.getBoolean(R.styleable.MixynLogoHeader_showAvatar, false)) {
            avatar.setVisibility(VISIBLE);
            avatar.setOnClickListener(v -> getContext().startActivity(new Intent(getContext(), ProfileActivity.class)));
        }
        a.recycle();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        // Also after coming back from Edit profile, where the photo may have changed.
        if (visibility == VISIBLE && avatar.getVisibility() == VISIBLE && getContext() instanceof Activity activity) {
            avatar.showMine(activity);
        }
    }

    public void setTitle(CharSequence text) {
        title.setText(text);
    }

    public void setOnActionClickListener(OnClickListener listener) {
        action.setOnClickListener(listener);
    }

    public void setOnSecondActionClickListener(OnClickListener listener) {
        secondAction.setOnClickListener(listener);
    }

    /** Shows or hides the dot on the main action. */
    public void setActionBadge(boolean on) {
        badge.setVisibility(on ? VISIBLE : GONE);
    }
}
