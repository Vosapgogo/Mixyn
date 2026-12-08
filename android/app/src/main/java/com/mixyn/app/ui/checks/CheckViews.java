package com.mixyn.app.ui.checks;

import android.content.res.TypedArray;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.widget.TextViewCompat;
import androidx.fragment.app.FragmentActivity;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.load.model.GlideUrl;
import com.bumptech.glide.load.model.LazyHeaders;
import com.bumptech.glide.load.resource.bitmap.FitCenter;
import com.bumptech.glide.load.resource.bitmap.RoundedCorners;
import com.mixyn.app.R;
import com.mixyn.app.api.ApiClient;
import com.mixyn.app.session.SessionStore;
import com.mixyn.app.ui.components.OptionsSheet;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** The parts every OutfitCHECK screen shows the same way: the photo, its labels and stars. */
public final class CheckViews {

    public static final int MAX_STARS = 5;

    private CheckViews() {
    }

    /** The photo as taken, with its background and rounded corners: what is sent to friends. */
    public static void photo(ImageView into, long checkId) {
        int corner = into.getResources().getDimensionPixelSize(R.dimen.radius_field);
        Glide.with(into).load(url(into, checkId, "photo")).diskCacheStrategy(DiskCacheStrategy.NONE)
                .transform(new FitCenter(), new RoundedCorners(corner)).into(into);
    }

    /** The person cut out of the photo: for the author's calendar. */
    public static void cutout(ImageView into, long checkId) {
        Glide.with(into).load(url(into, checkId, "cutout")).diskCacheStrategy(DiskCacheStrategy.NONE).into(into);
    }

    /**
     * These are not open pictures like an item's: the request carries the user's token, and no copy is
     * left on the phone's storage.
     */
    private static GlideUrl url(ImageView into, long checkId, String which) {
        String token = new SessionStore(into.getContext().getApplicationContext()).getToken();
        return new GlideUrl(ApiClient.imageUrl("api/checks/" + checkId + "/" + which),
                new LazyHeaders.Builder().addHeader("Authorization", "Bearer " + token).build());
    }

    /** The categories and seasons as small pills in a row; the row hides when there are none. */
    public static void labels(ViewGroup row, @Nullable List<String> tags, @Nullable List<String> seasons) {
        List<String> labels = new ArrayList<>();
        if (tags != null) labels.addAll(tags);
        if (seasons != null) labels.addAll(seasons);
        row.removeAllViews();
        row.setVisibility(labels.isEmpty() ? View.GONE : View.VISIBLE);
        int side = row.getResources().getDimensionPixelSize(R.dimen.space_s);
        int top = row.getResources().getDimensionPixelSize(R.dimen.space_xxs);
        for (String label : labels) {
            TextView pill = new TextView(row.getContext());
            TextViewCompat.setTextAppearance(pill, R.style.TextAppearance_Mixyn_Caption);
            pill.setTextColor(row.getContext().getColor(R.color.ink));
            pill.setBackgroundResource(R.drawable.bg_label_pill);
            pill.setPadding(side, top, side, top);
            pill.setText(label);
            row.addView(pill);
        }
    }

    /** Five stars showing a number, not to be tapped. */
    public static void smallStars(LinearLayout row, int stars) {
        row.removeAllViews();
        int size = row.getResources().getDimensionPixelSize(R.dimen.button_icon_size);
        for (int i = 1; i <= MAX_STARS; i++) {
            ImageView star = new ImageView(row.getContext());
            star.setImageResource(i <= stars ? R.drawable.ic_star : R.drawable.ic_star_empty);
            row.addView(star, new LinearLayout.LayoutParams(size, size));
        }
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setContentDescription(row.getContext().getString(R.string.check_stars_given, stars));
    }

    /** A sheet of chips from a names array and (optionally) the matching colors, as on an outfit's card. */
    public static void choose(FragmentActivity activity, String key, @StringRes int title, int namesArray,
            int colorsArray, List<String> chosen) {
        String[] names = activity.getResources().getStringArray(namesArray);
        TypedArray dots = colorsArray == 0 ? null : activity.getResources().obtainTypedArray(colorsArray);
        ArrayList<OptionsSheet.Option> options = new ArrayList<>();
        for (int i = 0; i < names.length; i++) {
            options.add(new OptionsSheet.Option(names[i], names[i], null, dots == null ? 0 : dots.getColor(i, 0)));
        }
        if (dots != null) dots.recycle();
        OptionsSheet.newInstance(key, activity.getString(title), OptionsSheet.Mode.CHIPS_MULTI, options,
                new ArrayList<>(chosen), null).show(activity.getSupportFragmentManager(), key);
    }

    /** What the sheet answered, in the order of its list rather than the order of the taps. */
    public static void onChosen(FragmentActivity activity, String key, int namesArray,
            Consumer<ArrayList<String>> then) {
        activity.getSupportFragmentManager().setFragmentResultListener(key, activity, (k, result) -> {
            ArrayList<String> values = result.getStringArrayList(OptionsSheet.RESULT_VALUES);
            if (values == null) return;
            ArrayList<String> ordered = new ArrayList<>();
            for (String name : activity.getResources().getStringArray(namesArray)) {
                if (values.contains(name)) ordered.add(name);
            }
            then.accept(ordered);
        });
    }
}
