package com.mixyn.app.ui.components;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.ComponentDialog;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.widget.TextViewCompat;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.mixyn.app.R;
import com.mixyn.app.ui.components.OptionsSheet.Option;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * The filter, on two levels. First a short list of departments (Tops, Bottoms… and the rows for
 * everything, such as Tags), each saying what is chosen in it. Tapping one shows only its own chips;
 * the arrow, or Back, returns to the list. Nothing changes until the user taps Show, whose number says
 * how many matches there will be; then the choices come back through the Fragment Result API.
 *
 * The screen that opens the sheet (the fragment, or else the activity) is its Host.
 */
public class DepartmentFilterSheet extends BottomSheetDialogFragment {

    /** Counts what would pass these choices, for the Show button. */
    public interface Host {
        int countMatches(DepartmentFilter filter);
    }

    /** One group of chips inside a section: which choices it sets, its title and its chips. */
    public static class Group implements Serializable {
        final String key;
        @Nullable
        final String title;
        final ArrayList<Option> options;

        public Group(String key, @Nullable String title, ArrayList<Option> options) {
            this.key = key;
            this.title = title;
            this.options = options;
        }
    }

    /** One row of the list and what it opens. */
    public static class Section implements Serializable {
        final String department;
        final String title;
        final ArrayList<Group> groups;

        public Section(String department, String title, ArrayList<Group> groups) {
            this.department = department;
            this.title = title;
            this.groups = groups;
        }
    }

    public static final String RESULT_FILTER = "filter";
    private static final String ARG_KEY = "key";
    private static final String ARG_SECTIONS = "sections";
    private static final String ARG_FILTER = "filter";
    private static final String STATE_OPEN = "open";
    private static final int LIST = -1;

    /** What is ticked right now: the sheet's own copy, so the caller's stays as it was. */
    private DepartmentFilter filter;
    private ArrayList<Section> sections;
    /** The section on screen, or LIST. */
    private int open = LIST;
    private LinearLayout content;
    private TextView title;
    private View back;
    private MaterialButton clear;
    private MaterialButton show;
    private OnBackPressedCallback backToList;

    public static DepartmentFilterSheet newInstance(String requestKey, ArrayList<Section> sections,
            DepartmentFilter filter) {
        Bundle args = new Bundle();
        args.putString(ARG_KEY, requestKey);
        args.putSerializable(ARG_SECTIONS, sections);
        args.putSerializable(ARG_FILTER, filter.copy());
        DepartmentFilterSheet sheet = new DepartmentFilterSheet();
        sheet.setArguments(args);
        return sheet;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_filter, container, false);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        sections = (ArrayList<Section>) requireArguments().getSerializable(ARG_SECTIONS);
        if (savedInstanceState != null) {
            filter = (DepartmentFilter) savedInstanceState.getSerializable(ARG_FILTER);
            open = savedInstanceState.getInt(STATE_OPEN);
        } else {
            filter = ((DepartmentFilter) requireArguments().getSerializable(ARG_FILTER)).copy();
            for (Section section : sections) {
                for (Group group : section.groups) {
                    List<String> offered = new ArrayList<>();
                    for (Option option : group.options) offered.add(option.value);
                    filter.keepOnly(section.department, group.key, offered);
                }
            }
        }

        content = view.findViewById(R.id.filter_groups);
        title = view.findViewById(R.id.filter_heading);
        back = view.findViewById(R.id.filter_back);
        clear = view.findViewById(R.id.filter_clear);
        show = view.findViewById(R.id.filter_show);
        backToList = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                showList();
            }
        };
        ((ComponentDialog) requireDialog()).getOnBackPressedDispatcher()
                .addCallback(getViewLifecycleOwner(), backToList);
        back.setOnClickListener(v -> showList());
        clear.setOnClickListener(v -> {
            if (open == LIST) {
                filter.clear();
                showList();
            } else {
                Section section = sections.get(open);
                for (Group group : section.groups) {
                    filter.keepOnly(section.department, group.key, List.of());
                }
                showSection(open);
            }
        });
        show.setOnClickListener(v -> finishWithResult());

        if (open == LIST) showList();
        else showSection(open);
    }

    @Override
    public void onStart() {
        super.onStart();
        // Open at full height straight away, so the buttons at the bottom are on screen.
        BottomSheetBehavior<View> behavior = BottomSheetBehavior.from((View) requireView().getParent());
        behavior.setSkipCollapsed(true);
        behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putSerializable(ARG_FILTER, filter);
        outState.putInt(STATE_OPEN, open);
    }

    // ----- The list of departments -----

    private void showList() {
        open = LIST;
        backToList.setEnabled(false);
        back.setVisibility(View.GONE);
        title.setText(R.string.filter_title);
        clear.setText(R.string.filter_clear);
        content.setMinimumHeight(0);
        content.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (int i = 0; i < sections.size(); i++) {
            int index = i;
            View row = inflater.inflate(R.layout.item_filter_row, content, false);
            ((TextView) row.findViewById(R.id.filter_row_title)).setText(sections.get(i).title);
            summarize(row, sections.get(i));
            row.setOnClickListener(v -> {
                content.setMinimumHeight(content.getHeight()); // the sheet doesn't jump to a smaller size
                showSection(index);
            });
            content.addView(row);
        }
        updateCount();
    }

    /** What is chosen in a section, as dots of the chosen colors and a line of names; "Any" if nothing. */
    private void summarize(View row, Section section) {
        List<String> names = new ArrayList<>();
        LinearLayout dots = row.findViewById(R.id.filter_row_dots);
        int gap = getResources().getDimensionPixelSize(R.dimen.space_xxs);
        for (Group group : section.groups) {
            List<String> ticked = filter.chosen(section.department, group.key);
            for (Option option : group.options) {
                if (!ticked.contains(option.value)) continue;
                names.add(option.label);
                if (DepartmentFilter.COLORS.equals(group.key)) {
                    ImageView dot = new ImageView(requireContext());
                    dot.setImageDrawable(ColorDots.dot(requireContext(), option.dotColor, R.dimen.chip_dot_size));
                    dot.setPadding(0, 0, gap, 0);
                    dots.addView(dot);
                }
            }
        }
        TextView summary = row.findViewById(R.id.filter_row_summary);
        summary.setText(names.isEmpty() ? getString(R.string.filter_any) : String.join(" · ", names));
    }

    // ----- One department -----

    private void showSection(int index) {
        open = index;
        Section section = sections.get(index);
        backToList.setEnabled(true);
        back.setVisibility(View.VISIBLE);
        title.setText(section.title);
        clear.setText(R.string.filter_clear_one);
        content.removeAllViews();
        for (Group group : section.groups) addGroup(section.department, group);
        updateCount();
    }

    /** A group's small title, if it has one, and its chips flowing over as many rows as they need. */
    private void addGroup(String department, Group group) {
        Context context = requireContext();
        if (group.title != null) {
            TextView label = new TextView(context, null, 0, R.style.Widget_Mixyn_CardLabel);
            label.setText(group.title);
            content.addView(label, withTopMargin(R.dimen.space_m));
        }
        ChipGroup chips = new ChipGroup(context);
        int gap = getResources().getDimensionPixelSize(R.dimen.space_xs);
        chips.setChipSpacingHorizontal(gap);
        chips.setChipSpacingVertical(gap);
        for (Option option : group.options) {
            TextView chip = OptionsSheet.chip(context, option);
            chip.setSelected(filter.chosen(department, group.key).contains(option.value));
            chip.setOnClickListener(v -> {
                chip.setSelected(!chip.isSelected());
                filter.toggle(department, group.key, option.value);
                updateCount();
            });
            chips.addView(chip);
        }
        content.addView(chips, withTopMargin(R.dimen.space_s));
    }

    private LinearLayout.LayoutParams withTopMargin(int dimen) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = getResources().getDimensionPixelSize(dimen);
        return params;
    }

    private void updateCount() {
        Host host = getParentFragment() instanceof Host parent ? parent : (Host) requireActivity();
        show.setText(getString(R.string.filter_show_count, host.countMatches(filter)));
    }

    private void finishWithResult() {
        Bundle result = new Bundle();
        result.putSerializable(RESULT_FILTER, filter);
        getParentFragmentManager().setFragmentResult(requireArguments().getString(ARG_KEY), result);
        dismiss();
    }
}
