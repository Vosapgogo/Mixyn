package com.mixyn.app.ui.components;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.mixyn.app.api.dto.ColorDto;
import com.mixyn.app.api.dto.ItemDto;
import com.mixyn.app.api.dto.OutfitDto;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What the filter sheet has ticked. Types, colors and seasons are chosen per department (tops, bottoms,
 * shoes…), so "an autumn sweater and blue trousers" can be asked for together. Tags, and a season for
 * the whole list, apply to everything.
 *
 * Inside one group one hit is enough (black OR white). The groups of one department must all be met by
 * the SAME piece. Departments add up: a list of clothes shows the matches of every chosen department; an
 * outfit must have a matching piece for every chosen department.
 *
 * A piece or an outfit with no season marked passes a season choice: nothing says it isn't for it.
 */
public class DepartmentFilter implements Serializable {

    public static final List<String> DEPARTMENTS = List.of(Categories.TOP, Categories.BOTTOM, Categories.SHOES,
            Categories.OUTERWEAR, Categories.BAG, Categories.ACCESSORY);
    /** The "department" of the choices that apply to everything. */
    public static final String EVERYTHING = "";
    public static final String TYPES = "types";
    public static final String COLORS = "colors";
    public static final String SEASONS = "seasons";
    public static final String TAGS = "tags";
    private static final String ALL_SEASONS = "All";

    /** By "department/group": "TOP/types" → ["SWEATER"], "/tags" → ["Work"]. No empty lists. */
    private final HashMap<String, ArrayList<String>> chosen = new HashMap<>();

    private static String key(String department, String group) {
        return department + "/" + group;
    }

    public List<String> chosen(String department, String group) {
        List<String> values = chosen.get(key(department, group));
        return values == null ? List.of() : values;
    }

    /** Ticks the value, or unticks it if it was ticked. */
    public void toggle(String department, String group, String value) {
        ArrayList<String> values = chosen.computeIfAbsent(key(department, group), k -> new ArrayList<>());
        if (!values.remove(value)) values.add(value);
        if (values.isEmpty()) chosen.remove(key(department, group));
    }

    /** Unticks what isn't offered any more (the last piece of that color was removed, say). */
    public void keepOnly(String department, String group, Collection<String> offered) {
        List<String> values = chosen.get(key(department, group));
        if (values == null) return;
        values.retainAll(offered);
        if (values.isEmpty()) chosen.remove(key(department, group));
    }

    /** How many choices are ticked in all. */
    public int count() {
        int count = 0;
        for (List<String> values : chosen.values()) count += values.size();
        return count;
    }

    public boolean has(String department) {
        for (String key : chosen.keySet()) {
            if (key.startsWith(department + "/")) return true;
        }
        return false;
    }

    public void clear() {
        chosen.clear();
    }

    public void clear(String department) {
        chosen.keySet().removeIf(key -> key.startsWith(department + "/"));
    }

    @NonNull
    public DepartmentFilter copy() {
        DepartmentFilter copy = new DepartmentFilter();
        for (Map.Entry<String, ArrayList<String>> entry : chosen.entrySet()) {
            copy.chosen.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        }
        return copy;
    }

    // ----- Does it match? -----

    /** Whether the piece has what is chosen for this department (not whether it belongs to it). */
    public boolean fits(ItemDto item, String department) {
        List<String> types = chosen(department, TYPES);
        List<String> colors = chosen(department, COLORS);
        return (types.isEmpty() || types.contains(item.type))
                && (colors.isEmpty() || overlap(colorCodes(item), colors))
                && inSeason(item.seasons, chosen(department, SEASONS));
    }

    /** The pieces of one department's carousel that pass. */
    public List<ItemDto> narrow(String department, List<ItemDto> pieces) {
        List<ItemDto> passing = new ArrayList<>();
        for (ItemDto item : pieces) {
            if (fits(item, department)) passing.add(item);
        }
        return passing;
    }

    /** A piece in a list of clothes. With departments chosen, it must be a match of one of them. */
    public boolean matches(ItemDto item) {
        if (!passesEverything(item.tags, item.seasons)) return false;
        boolean anyDepartment = false;
        for (String department : DEPARTMENTS) {
            if (!has(department)) continue;
            anyDepartment = true;
            boolean belongs = department.equals(item.category) || department.equals(item.alsoCategory);
            if (belongs && fits(item, department)) return true;
        }
        return !anyDepartment;
    }

    /** A saved outfit: every chosen department needs a piece of its own in the outfit that fits. */
    public boolean matches(OutfitDto outfit) {
        if (!passesEverything(outfit.tags, outfit.seasons)) return false;
        for (String department : DEPARTMENTS) {
            if (!has(department)) continue;
            boolean found = false;
            for (OutfitDto.Piece piece : outfit.pieces) {
                found |= department.equals(departmentOf(piece)) && fits(piece.item, department);
            }
            if (!found) return false;
        }
        return true;
    }

    /** The department a piece of an outfit stands in: where it is worn, the under layer being a top. */
    public static String departmentOf(OutfitDto.Piece piece) {
        return OutfitDto.Piece.UNDER.equals(piece.slot) ? Categories.TOP : piece.slot;
    }

    private boolean passesEverything(@Nullable List<String> tags, @Nullable List<String> seasons) {
        List<String> wanted = chosen(EVERYTHING, TAGS);
        return (wanted.isEmpty() || overlap(tags, wanted)) && inSeason(seasons, chosen(EVERYTHING, SEASONS));
    }

    private static boolean inSeason(@Nullable List<String> marked, List<String> wanted) {
        return wanted.isEmpty() || marked == null || marked.isEmpty() || marked.contains(ALL_SEASONS)
                || overlap(marked, wanted);
    }

    private static List<String> colorCodes(ItemDto item) {
        List<String> codes = new ArrayList<>();
        if (item.colors != null) {
            for (ColorDto color : item.colors) codes.add(color.code);
        }
        return codes;
    }

    private static boolean overlap(@Nullable Collection<String> has, Collection<String> wanted) {
        if (has == null) return false;
        for (String value : wanted) {
            if (has.contains(value)) return true;
        }
        return false;
    }
}
