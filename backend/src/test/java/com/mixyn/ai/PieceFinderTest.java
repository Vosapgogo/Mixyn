package com.mixyn.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.mixyn.ai.PieceFinder.Found;
import com.mixyn.ai.PieceFinder.Piece;
import com.mixyn.ai.TaggingService.Box;
import com.mixyn.item.Category;
import com.mixyn.item.ItemColor;
import com.mixyn.item.ItemType;

import tools.jackson.databind.ObjectMapper;

/** The AI's list of pieces is untrusted input: only pieces that can really be cut out come through. */
class PieceFinderTest {

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void readsEveryPieceOfAnOutfitOnAPerson() throws Exception {
        Found found = PieceFinder.validate(json.readTree("""
                {"onPerson": true, "pieces": [
                  {"type": "CARDIGAN", "category": "TOP", "colors": ["BURGUNDY", "BLUE"],
                   "box": [200, 300, 520, 700], "covered": false},
                  {"type": "TROUSERS", "category": "BOTTOM", "colors": ["BROWN"],
                   "box": [500, 350, 950, 650], "covered": true}]}"""));

        assertTrue(found.onPerson());
        assertEquals(2, found.pieces().size());
        Piece trousers = found.pieces().get(1);
        assertEquals(ItemType.TROUSERS, trousers.type());
        assertEquals(Category.BOTTOM, trousers.category());
        assertEquals(List.of(ItemColor.BROWN), trousers.colors());
        assertEquals(new Box(500, 350, 950, 650), trousers.box());
        assertTrue(trousers.covered());
    }

    @Test
    void leavesOutAPieceWithoutAUsableBox() throws Exception {
        Found found = PieceFinder.validate(json.readTree("""
                {"onPerson": false, "pieces": [
                  {"type": "CAP", "category": "ACCESSORY", "colors": ["BLACK"], "box": [10, 10, 5, 50]},
                  {"type": "SHIRT", "category": "TOP", "colors": ["RED"], "box": [100, 100, 400, 400]}]}"""));

        assertFalse(found.onPerson());
        assertEquals(1, found.pieces().size());
        assertEquals(Category.TOP, found.pieces().get(0).category());
        assertFalse(found.pieces().get(0).covered());
    }

    @Test
    void joinsTwoBootsSideBySideIntoOnePairButNotBootsFarApart() throws Exception {
        Found found = PieceFinder.validate(json.readTree("""
                {"onPerson": true, "pieces": [
                  {"type": "BOOTS", "category": "SHOES", "colors": ["BROWN"], "box": [700, 350, 920, 420]},
                  {"type": "TROUSERS", "category": "BOTTOM", "colors": ["BROWN"], "box": [450, 360, 880, 600]},
                  {"type": "BOOTS", "category": "SHOES", "colors": ["BROWN"], "box": [730, 410, 900, 520],
                   "covered": true}]}"""));

        assertEquals(2, found.pieces().size());
        Piece pair = found.pieces().get(0);
        assertEquals(new Box(700, 350, 920, 520), pair.box());
        assertTrue(pair.covered());

        List<Piece> apart = PieceFinder.joinPairs(List.of(
                new Piece(ItemType.BOOTS, Category.SHOES, List.of(), new Box(0, 0, 100, 100), false),
                new Piece(ItemType.BOOTS, Category.SHOES, List.of(), new Box(0, 600, 100, 700), false)));
        assertEquals(2, apart.size());
    }

    @Test
    void keepsAPieceWhoseTypeIsNotOnTheList() throws Exception {
        Found found = PieceFinder.validate(json.readTree("""
                {"pieces": [{"type": "CAPE", "category": "CLOAK", "box": [0, 0, 1000, 1000]}]}"""));

        assertEquals(1, found.pieces().size());
        assertNull(found.pieces().get(0).type());
        assertNull(found.pieces().get(0).category());
        assertTrue(found.pieces().get(0).colors().isEmpty());
    }
}
