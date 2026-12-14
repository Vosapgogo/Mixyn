package com.mixyn.app.ui.components;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ImageSpan;

import androidx.annotation.ColorInt;
import androidx.annotation.DimenRes;
import androidx.core.content.ContextCompat;

import com.mixyn.app.R;
import com.mixyn.app.api.dto.ColorDto;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Color names with a little square of the color in front of each. */
public final class ColorText {

    /** "[[NAVY|navy]]" in a stylist's reply: the palette color and the word as it reads. */
    private static final Pattern MARK = Pattern.compile("\\[\\[([A-Z_]+)\\|([^\\[\\]|]*)\\]\\]");

    private ColorText() {
    }

    /** A rounded square of the color; the thin outline keeps white and cream visible. */
    public static Drawable square(Context context, @ColorInt int color, @DimenRes int sizeRes) {
        int size = context.getResources().getDimensionPixelSize(sizeRes);
        GradientDrawable square = new GradientDrawable();
        square.setColor(color);
        square.setCornerRadius(size / 4f);
        square.setStroke(context.getResources().getDimensionPixelSize(R.dimen.stroke),
                ContextCompat.getColor(context, R.color.line));
        square.setSize(size, size);
        square.setBounds(0, 0, size, size);
        return square;
    }

    /** Adds the square and the word; a color the app doesn't know yet adds only the word. */
    public static void append(Context context, SpannableStringBuilder text, String hex, String word) {
        if (hex != null) {
            int start = text.length();
            // A no-break space keeps the square on the word's line.
            text.append("\u25A0\u00A0");
            text.setSpan(new ImageSpan(square(context, Color.parseColor(hex), R.dimen.color_mark_size),
                    ImageSpan.ALIGN_BASELINE), start, start + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        text.append(word);
    }

    /** A reply with its marks turned into squares. @param colors the palette by code */
    public static CharSequence marked(Context context, String reply, Map<String, ColorDto> colors) {
        SpannableStringBuilder text = new SpannableStringBuilder();
        Matcher mark = MARK.matcher(reply);
        int end = 0;
        while (mark.find()) {
            text.append(reply, end, mark.start());
            ColorDto color = colors.get(mark.group(1));
            append(context, text, color == null ? null : color.hex, mark.group(2));
            end = mark.end();
        }
        return text.append(reply.substring(end));
    }

    /** The colors a reply names, once each, in the order they come. */
    public static List<ColorDto> named(String reply, Map<String, ColorDto> colors) {
        Set<ColorDto> named = new LinkedHashSet<>();
        Matcher mark = MARK.matcher(reply);
        while (mark.find()) {
            ColorDto color = colors.get(mark.group(1));
            if (color != null) named.add(color);
        }
        return new ArrayList<>(named);
    }
}
