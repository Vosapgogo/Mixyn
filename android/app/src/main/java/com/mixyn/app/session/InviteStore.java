package com.mixyn.app.session;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;

/** The code of an opened invitation link, kept until there is an account to add the friend to. */
public class InviteStore {

    private static final String CODE = "code";

    private final SharedPreferences prefs;

    public InviteStore(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences("mixyn_invite", Context.MODE_PRIVATE);
    }

    public void save(String code) {
        prefs.edit().putString(CODE, code).apply();
    }

    @Nullable
    public String get() {
        return prefs.getString(CODE, null);
    }

    public void clear() {
        prefs.edit().remove(CODE).apply();
    }
}
