package com.mixyn.app.ui.additem;

import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.mixyn.app.R;

/** "Add clothes" asks one thing first: take photos now, or pick them from the gallery. */
public class AddSourceSheet extends BottomSheetDialogFragment {

    /** The fragment result a screen that wants the new item back listens for. */
    public static final String REQUEST_KEY = "add_source";
    public static final String RESULT_CAMERA = "camera";
    private static final String ARG_FOR_RESULT = "forResult";

    /** The usual sheet: the choice opens Add clothes. */
    public static void show(FragmentManager fragments) {
        show(fragments, false);
    }

    /** For a screen that opens Add clothes for result itself: the choice comes back under REQUEST_KEY. */
    public static void showForResult(FragmentManager fragments) {
        show(fragments, true);
    }

    private static void show(FragmentManager fragments, boolean forResult) {
        AddSourceSheet sheet = new AddSourceSheet();
        Bundle args = new Bundle();
        args.putBoolean(ARG_FOR_RESULT, forResult);
        sheet.setArguments(args);
        sheet.show(fragments, REQUEST_KEY);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_add_source, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        row(view.findViewById(R.id.source_camera), R.string.add_source_camera, R.string.add_source_camera_hint, true);
        row(view.findViewById(R.id.source_gallery), R.string.add_source_gallery, R.string.add_source_gallery_hint,
                false);
    }

    /** A row with its name and, smaller and muted under it, what it does. */
    private void row(TextView row, @StringRes int name, @StringRes int hint, boolean camera) {
        String title = getString(name);
        SpannableString text = new SpannableString(title + "\n" + getString(hint));
        int from = title.length() + 1;
        text.setSpan(new RelativeSizeSpan(0.8f), from, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setSpan(new ForegroundColorSpan(ContextCompat.getColor(requireContext(), R.color.ink_muted)),
                from, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        row.setText(text);
        row.setOnClickListener(v -> {
            if (requireArguments().getBoolean(ARG_FOR_RESULT)) {
                Bundle result = new Bundle();
                result.putBoolean(RESULT_CAMERA, camera);
                getParentFragmentManager().setFragmentResult(REQUEST_KEY, result);
            } else {
                AddItemActivity.start(requireContext(), camera);
            }
            dismiss();
        });
    }
}
