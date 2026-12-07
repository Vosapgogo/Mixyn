package com.mixyn.app.ui.components;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.TypedArray;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.method.HideReturnsTransformationMethod;
import android.text.method.PasswordTransformationMethod;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.AutoCompleteTextView;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.widget.TextViewCompat;

import com.mixyn.app.R;

/**
 * The one input field used on every form: label, rounded box, optional show/hide for passwords,
 * and an error line. The box is an AutoCompleteTextView so the same component can suggest values (City).
 * As a search field it has no label: a magnifier at the start, and a cross that empties it at the end.
 */
public class MixynTextField extends LinearLayout {

    private static final int TYPE_TEXT = 0;
    private static final int TYPE_NAME = 1;
    private static final int TYPE_EMAIL = 2;
    private static final int TYPE_PASSWORD = 3;
    private static final int TYPE_MULTILINE = 4;
    private static final int TYPE_SEARCH = 5;

    private final TextView label;
    private final AutoCompleteTextView input;
    private final ImageButton toggle;
    private final TextView error;
    private boolean password;
    private boolean passwordVisible;

    public MixynTextField(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setOrientation(VERTICAL);
        LayoutInflater.from(context).inflate(R.layout.view_text_field, this, true);
        label = findViewById(R.id.field_label);
        input = findViewById(R.id.field_input);
        toggle = findViewById(R.id.field_toggle);
        error = findViewById(R.id.field_error);

        TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.MixynTextField);
        label.setText(a.getString(R.styleable.MixynTextField_label));
        input.setHint(a.getString(R.styleable.MixynTextField_hint));
        int type = a.getInt(R.styleable.MixynTextField_fieldType, TYPE_TEXT);
        int maxLength = a.getInt(R.styleable.MixynTextField_android_maxLength, 0);
        a.recycle();
        if (maxLength > 0) input.setFilters(new InputFilter[] {new InputFilter.LengthFilter(maxLength)});

        // Each field gets its own id so Android can restore typed text after rotation.
        input.setId(View.generateViewId());
        applyType(type);

        // Once the user starts fixing the field, the red error goes away.
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (error.getVisibility() == VISIBLE) setError(null);
            }
        });
    }

    private void applyType(int type) {
        if (type == TYPE_MULTILINE) {
            // A taller box for a few sentences; the keyboard's Enter adds a line.
            input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                    | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            input.setSingleLine(false);
            input.setGravity(Gravity.TOP | Gravity.START);
            input.getLayoutParams().height = getResources().getDimensionPixelSize(R.dimen.field_height_multiline);
            int pad = getResources().getDimensionPixelSize(R.dimen.space_m);
            input.setPadding(pad, pad, pad, pad);
            input.setTypeface(getResources().getFont(R.font.inter));
            return;
        }
        // Must come first: setSingleLine() replaces the transformation method and would unmask passwords.
        input.setSingleLine(true);
        // The keyboard shows "Next" and moves to the following field; the last one gets "Done" automatically.
        input.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        switch (type) {
            case TYPE_NAME -> input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PERSON_NAME
                    | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
            case TYPE_EMAIL -> input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
            case TYPE_SEARCH -> applySearch();
            case TYPE_PASSWORD -> {
                password = true;
                input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
                input.setTransformationMethod(PasswordTransformationMethod.getInstance());
                input.setPaddingRelative(input.getPaddingStart(), 0,
                        getResources().getDimensionPixelSize(R.dimen.icon_button_size), 0);
                toggle.setVisibility(VISIBLE);
                toggle.setOnClickListener(v -> togglePassword());
            }
            default -> input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        }
        input.setTypeface(getResources().getFont(R.font.inter));
    }

    /** No label; a magnifier inside the box; the button at the end is a cross, shown while there is text. */
    private void applySearch() {
        label.setVisibility(GONE);
        error.setVisibility(GONE); // a search is never wrong
        input.setBackgroundResource(R.drawable.bg_search);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        input.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_search, 0, 0, 0);
        input.setCompoundDrawablePadding(getResources().getDimensionPixelSize(R.dimen.space_s));
        TextViewCompat.setCompoundDrawableTintList(input,
                ColorStateList.valueOf(ContextCompat.getColor(getContext(), R.color.ink_muted)));
        input.setPaddingRelative(input.getPaddingStart(), 0,
                getResources().getDimensionPixelSize(R.dimen.icon_button_size), 0);
        toggle.setImageResource(R.drawable.ic_close);
        toggle.setContentDescription(getContext().getString(R.string.search_clear));
        toggle.setOnClickListener(v -> input.setText(""));
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                toggle.setVisibility(s.length() > 0 ? VISIBLE : GONE);
            }
        });
    }

    private void togglePassword() {
        passwordVisible = !passwordVisible;
        input.setTransformationMethod(passwordVisible
                ? HideReturnsTransformationMethod.getInstance()
                : PasswordTransformationMethod.getInstance());
        input.setSelection(input.length());
        toggle.setImageResource(passwordVisible ? R.drawable.ic_eye_off : R.drawable.ic_eye);
        toggle.setContentDescription(getContext().getString(passwordVisible ? R.string.hide_password : R.string.show_password));
    }

    public AutoCompleteTextView getInput() {
        return input;
    }

    /** The typed value, trimmed (passwords are returned exactly as typed). */
    public String getValue() {
        String value = input.getText().toString();
        return password ? value : value.trim();
    }

    public void setValue(String value) {
        input.setText(value);
    }

    /** Shows an error under the field; pass null to clear it. */
    public void setError(@Nullable CharSequence message) {
        error.setText(message);
        error.setVisibility(message == null ? INVISIBLE : VISIBLE);
        input.setBackgroundResource(message == null ? R.drawable.bg_field : R.drawable.bg_field_error);
    }
}
