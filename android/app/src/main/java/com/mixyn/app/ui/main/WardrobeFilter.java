package com.mixyn.app.ui.main;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.os.Bundle;


import com.mixyn.app.R;
import com.mixyn.app.api.dto.ColorDto;
import com.mixyn.app.api.dto.ItemDto;
import com.mixyn.app.api.dto.OutfitDto;
import com.mixyn.app.ui.components.DepartmentFilter;
import com.mixyn.app.ui.components.DepartmentFilterSheet.Group;
import com.mixyn.app.ui.components.DepartmentFilterSheet.Section;
import com.mixyn.app.ui.components.ItemNames;
import com.mixyn.app.ui.components.OptionsSheet.Option;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What narrows a list on Home down: the choices made in the filter sheet (see DepartmentFilter) and the
 * text typed into search. The Clothes tab and the Outfits tab each have one. The lists are already on
 * the phone in full, so filtering happens here and needs no request.
 *
 * Search looks at what a piece is called: the name the user gave it, else its color and type ("Black
 * sneakers"), and at its type. An outfit matches when one of its pieces does.
 */
public class WardrobeFilter implements Serializable {

    private static final String ALL_SEASONS = "All";
    /** The departments' titles, in the order of DepartmentFilter.DEPARTMENTS. */
    private static final int[] TITLES = {R.string.filter_tops, R.string.filter_bottoms, R.string.filter_shoes,
            R.string.filter_outerwear, R.string.filter_bags, R.string.filter_accessories};

    private DepartmentFilter choices = new DepartmentFilter();
    private String query = "";

    /** How many choices are ticked in the sheet (the search text isn't one of them). */
    public int count() {
        return choices.count();
    }

    /** True when something is narrowing the list: a ticked choice or a typed search. */
    public boolean isActive() {
        return count() > 0 || !query.isEmpty();
    }

    public void setQuery(String typed) {
        query = typed.trim().toLowerCase(Locale.ROOT);
    }

    public void clear() {
        choices.clear();
    }

    public DepartmentFilter choices() {
        return choices;
    }

    /** Takes over what the user ticked in the filter sheet. */
    public void setChoices(DepartmentFilter chosen) {
        choices = chosen;
    }

    // ----- Does it match? -----

    public boolean matches(Context context, ItemDto item) {
        return matches(context, item, choices);
    }

    public boolean matches(Context context, OutfitDto outfit) {
        return matches(context, outfit, choices);
    }

    /** As the list would be with these choices: the sheet counts with it before they are applied. */
    public boolean matches(Context context, ItemDto item, DepartmentFilter wanted) {
        return wanted.matches(item) && (query.isEmpty() || isCalled(context, item));
    }

    public boolean matches(Context context, OutfitDto outfit, DepartmentFilter wanted) {
        boolean called = query.isEmpty();
        for (OutfitDto.Piece piece : outfit.pieces) called = called || isCalled(context, piece.item);
        return called && wanted.matches(outfit);
    }

    private boolean isCalled(Context context, ItemDto item) {
        return ItemNames.of(context, item).toLowerCase(Locale.ROOT).contains(query)
                || (item.typeLabel != null && item.typeLabel.toLowerCase(Locale.ROOT).contains(query));
    }

    // ----- What the filter sheet offers -----

    /** The clothes' departments, then tags and a season for everything. */
    public static ArrayList<Section> sectionsForClothes(Context context, List<ItemDto> clothes) {
        Map<String, List<ItemDto>> pieces = new LinkedHashMap<>();
        for (ItemDto item : clothes) {
            add(pieces, item.category, item);
            add(pieces, item.alsoCategory, item); // a cardigan is outerwear too
        }
        ArrayList<Section> sections = departmentSections(context, pieces);
        sections.add(forEverything(context, R.string.filter_tags, DepartmentFilter.TAGS, tagOptions(context)));
        sections.add(forEverything(context, R.string.filter_season, DepartmentFilter.SEASONS, seasonOptions(context)));
        return sections;
    }

    /** The departments of the pieces in the outfits, then the outfits' own category and season. */
    public static ArrayList<Section> sectionsForOutfits(Context context, List<OutfitDto> outfits) {
        Map<String, List<ItemDto>> pieces = new LinkedHashMap<>();
        for (OutfitDto outfit : outfits) {
            for (OutfitDto.Piece piece : outfit.pieces) {
                add(pieces, DepartmentFilter.departmentOf(piece), piece.item);
            }
        }
        ArrayList<Section> sections = departmentSections(context, pieces);
        sections.add(forEverything(context, R.string.filter_outfit_category, DepartmentFilter.TAGS,
                tagOptions(context)));
        sections.add(forEverything(context, R.string.filter_season, DepartmentFilter.SEASONS, seasonOptions(context)));
        return sections;
    }

    private static void add(Map<String, List<ItemDto>> pieces, String department, ItemDto item) {
        if (department != null) pieces.computeIfAbsent(department, key -> new ArrayList<>()).add(item);
    }

    /**
     * For every department that has pieces: their types and colors, and the seasons. The canvas filter
     * offers the same.
     */
    public static ArrayList<Section> departmentSections(Context context, Map<String, List<ItemDto>> pieces) {
        ArrayList<Section> sections = new ArrayList<>();
        for (int i = 0; i < DepartmentFilter.DEPARTMENTS.size(); i++) {
            String department = DepartmentFilter.DEPARTMENTS.get(i);
            List<ItemDto> own = pieces.get(department);
            if (own == null) continue;
            ArrayList<Group> groups = new ArrayList<>();
            addGroup(groups, DepartmentFilter.TYPES, context.getString(R.string.filter_type), typeOptions(own));
            addGroup(groups, DepartmentFilter.COLORS, context.getString(R.string.filter_color), colorOptions(own));
            addGroup(groups, DepartmentFilter.SEASONS, context.getString(R.string.filter_season),
                    seasonOptions(context));
            sections.add(new Section(department, context.getString(TITLES[i]), groups));
        }
        return sections;
    }

    private static void addGroup(ArrayList<Group> groups, String key, String title, ArrayList<Option> options) {
        if (!options.isEmpty()) groups.add(new Group(key, title, options));
    }

    private static Section forEverything(Context context, int title, String key, ArrayList<Option> options) {
        ArrayList<Group> groups = new ArrayList<>();
        groups.add(new Group(key, null, options));
        return new Section(DepartmentFilter.EVERYTHING, context.getString(title), groups);
    }

    /** Every color these clothes have, once, with its dot. The canvas filter offers them too. */
    public static ArrayList<Option> colorOptions(List<ItemDto> clothes) {
        Map<String, Option> byCode = new LinkedHashMap<>();
        for (ItemDto item : clothes) {
            if (item.colors == null) continue;
            for (ColorDto color : item.colors) {
                byCode.putIfAbsent(color.code, new Option(color.code, color.label, null, Color.parseColor(color.hex)));
            }
        }
        return new ArrayList<>(byCode.values());
    }

    /**
     * Every type these clothes have (Blazer, Jeans…), once, in alphabetical order. The canvas filter
     * offers them too.
     */
    public static ArrayList<Option> typeOptions(List<ItemDto> clothes) {
        Map<String, Option> byCode = new LinkedHashMap<>();
        for (ItemDto item : clothes) {
            if (item.type != null) byCode.putIfAbsent(item.type, new Option(item.type, item.typeLabel, null, 0));
        }
        ArrayList<Option> options = new ArrayList<>(byCode.values());
        options.sort((a, b) -> a.label.compareToIgnoreCase(b.label));
        return options;
    }

    /** The fixed tag list with its dots, as on the item card. */
    private static ArrayList<Option> tagOptions(Context context) {
        String[] names = context.getResources().getStringArray(R.array.tag_names);
        TypedArray dots = context.getResources().obtainTypedArray(R.array.tag_colors);
        ArrayList<Option> options = new ArrayList<>();
        for (int i = 0; i < names.length; i++) options.add(new Option(names[i], names[i], null, dots.getColor(i, 0)));
        dots.recycle();
        return options;
    }

    /** The four seasons. "All" isn't offered: something marked for all seasons matches whichever is chosen. */
    private static ArrayList<Option> seasonOptions(Context context) {
        ArrayList<Option> options = new ArrayList<>();
        for (String name : context.getResources().getStringArray(R.array.season_names)) {
            if (!ALL_SEASONS.equals(name)) options.add(new Option(name, name, null, 0));
        }
        return options;
    }
}
