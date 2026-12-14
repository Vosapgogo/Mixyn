package com.mixyn.app.ui.components;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.mixyn.app.api.dto.ColorDto;
import com.mixyn.app.api.dto.ItemDto;
import com.mixyn.app.api.dto.OutfitDto;

import org.junit.Test;

import java.util.List;

public class DepartmentFilterTest {

    private static ItemDto item(String category, String type, String color, String... seasons) {
        ItemDto item = new ItemDto();
        item.category = category;
        item.type = type;
        ColorDto dto = new ColorDto();
        dto.code = color;
        item.colors = List.of(dto);
        item.seasons = List.of(seasons);
        return item;
    }

    private static OutfitDto outfit(ItemDto top, ItemDto bottom) {
        OutfitDto outfit = new OutfitDto();
        outfit.pieces = List.of(new OutfitDto.Piece("TOP", top), new OutfitDto.Piece("BOTTOM", bottom));
        return outfit;
    }

    private final ItemDto autumnSweater = item("TOP", "SWEATER", "BEIGE", "Autumn");
    private final ItemDto summerTee = item("TOP", "T_SHIRT", "BLUE", "Summer");
    private final ItemDto blueJeans = item("BOTTOM", "JEANS", "BLUE");
    private final ItemDto blackTrousers = item("BOTTOM", "TROUSERS", "BLACK");

    /** "An autumn sweater and blue trousers": each choice stays in its own department. */
    private static DepartmentFilter autumnSweaterAndBlueBottoms() {
        DepartmentFilter filter = new DepartmentFilter();
        filter.toggle("TOP", DepartmentFilter.TYPES, "SWEATER");
        filter.toggle("TOP", DepartmentFilter.SEASONS, "Autumn");
        filter.toggle("BOTTOM", DepartmentFilter.COLORS, "BLUE");
        return filter;
    }

    @Test
    public void clothesShowTheMatchesOfEveryChosenDepartment() {
        DepartmentFilter filter = autumnSweaterAndBlueBottoms();
        assertTrue(filter.matches(autumnSweater));
        assertTrue(filter.matches(blueJeans));
        assertFalse(filter.matches(summerTee));
        assertFalse(filter.matches(blackTrousers));
        assertFalse(filter.matches(item("SHOES", "BOOTS", "BLUE")));
    }

    @Test
    public void anOutfitNeedsAMatchInEveryChosenDepartment() {
        DepartmentFilter filter = autumnSweaterAndBlueBottoms();
        assertTrue(filter.matches(outfit(autumnSweater, blueJeans)));
        assertFalse(filter.matches(outfit(autumnSweater, blackTrousers)));
        assertFalse(filter.matches(outfit(summerTee, blueJeans)));
    }

    @Test
    public void oneDepartmentsChoicesMustBeMetByOnePiece() {
        DepartmentFilter filter = new DepartmentFilter();
        filter.toggle("TOP", DepartmentFilter.TYPES, "SWEATER");
        filter.toggle("TOP", DepartmentFilter.COLORS, "BLUE");
        assertFalse(filter.matches(outfit(autumnSweater, blueJeans)));
    }

    @Test
    public void aPieceWithoutSeasonPassesASeason() {
        DepartmentFilter filter = new DepartmentFilter();
        filter.toggle("BOTTOM", DepartmentFilter.SEASONS, "Winter");
        assertTrue(filter.matches(blueJeans));
        assertTrue(filter.matches(item("BOTTOM", "JEANS", "BLUE", "All")));
        assertFalse(filter.matches(item("BOTTOM", "SHORTS", "BLUE", "Summer")));
    }

    @Test
    public void aCardiganIsAlsoOuterwear() {
        ItemDto cardigan = item("TOP", "CARDIGAN", "GREY");
        cardigan.alsoCategory = "OUTERWEAR";
        DepartmentFilter filter = new DepartmentFilter();
        filter.toggle("OUTERWEAR", DepartmentFilter.TYPES, "CARDIGAN");
        assertTrue(filter.matches(cardigan));
    }

    @Test
    public void tickingTwiceUnticks() {
        DepartmentFilter filter = autumnSweaterAndBlueBottoms();
        filter.toggle("BOTTOM", DepartmentFilter.COLORS, "BLUE");
        assertFalse(filter.has("BOTTOM"));
        assertTrue(filter.matches(summerTee) == false && filter.matches(autumnSweater));
    }
}
