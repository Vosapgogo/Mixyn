package com.mixyn.item;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.mixyn.ai.PieceFinder.Piece;
import com.mixyn.ai.TaggingService.Box;

/** Which pieces of an outfit photo are worth cutting out on their own. */
class PieceRulesTest {

    private static final Piece CARDIGAN = piece(ItemType.CARDIGAN, Category.TOP, new Box(250, 300, 560, 700), false);

    @Test
    void aTopUnderACardiganIsLeftOutBecauseItsPictureWouldRepeatTheCardigan() {
        Piece tShirt = piece(ItemType.T_SHIRT, Category.TOP, new Box(260, 380, 580, 640), true);

        assertTrue(ItemService.underAnother(tShirt, List.of(CARDIGAN, tShirt)));
    }

    @Test
    void trousersUnderACardiganHemAreKeptBecauseTheyAreCutWithAnotherMask() {
        Piece trousers = piece(ItemType.TROUSERS, Category.BOTTOM, new Box(500, 380, 900, 620), true);

        assertFalse(ItemService.underAnother(trousers, List.of(CARDIGAN, trousers)));
    }

    @Test
    void aPartlyHiddenTopOutsideTheOtherPiecesIsKept() {
        Piece scarf = piece(ItemType.T_SHIRT, Category.TOP, new Box(100, 0, 300, 200), true);

        assertFalse(ItemService.underAnother(scarf, List.of(CARDIGAN, scarf)));
    }

    private static Piece piece(ItemType type, Category category, Box box, boolean covered) {
        return new Piece(type, category, List.of(), box, covered, true);
    }
}
