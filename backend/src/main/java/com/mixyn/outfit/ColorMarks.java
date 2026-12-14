package com.mixyn.outfit;

import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.mixyn.item.ItemColor;

/**
 * The color names in a stylist's reply, marked "[[NAVY|navy]]": the palette color and the word as it
 * reads in the sentence, in any language. The app draws a swatch of that color next to the word.
 */
final class ColorMarks {

    private static final Pattern MARK = Pattern.compile("\\[\\[([^\\[\\]|]*)\\|([^\\[\\]|]*)\\]\\]");
    /** What a cut left of the last mark. */
    private static final Pattern CUT = Pattern.compile("\\[\\[?[^\\]]*\\]?$");

    static final String CODES = Arrays.stream(ItemColor.values()).map(Enum::name).collect(Collectors.joining(", "));

    private ColorMarks() {
    }

    /** Keeps the marks of palette colors; any other mark leaves only its word. */
    static String check(String reply) {
        return MARK.matcher(reply).replaceAll(mark -> {
            ItemColor color = ItemColor.from(mark.group(1));
            return Matcher.quoteReplacement(color == null ? mark.group(2)
                    : "[[" + color.name() + "|" + mark.group(2) + "]]");
        });
    }

    /** The reply in plain words, for an app that doesn't know the marks. */
    static String strip(String reply) {
        return MARK.matcher(reply).replaceAll("$2");
    }

    /** A reply no longer than max characters, without half a mark at its end. */
    static String cut(String reply, int max) {
        if (reply.length() <= max) {
            return reply;
        }
        String head = reply.substring(0, max);
        int open = head.lastIndexOf('[');
        if (open >= 0 && head.indexOf("]]", open) < 0) {
            head = CUT.matcher(head).replaceFirst("");
        }
        return head.trim() + "…";
    }
}
