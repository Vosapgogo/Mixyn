package com.mixyn.ai;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The mask clean-up: an unsure mask goes in, the mask of a solid object comes out. */
class CutoutServiceTest {

    @Test
    void tellsACleanCutoutFromOneTheModelWasUnsureAbout() {
        // Clean: background, a two-pixel soft edge, then a solid piece.
        int[] clean = {0, 0, 0, 90, 180, 255, 255, 255, 255, 255, 255, 255};
        // Unsure: half-seen stripes across most of the piece.
        int[] mushy = {0, 0, 255, 60, 80, 255, 40, 70, 120, 255, 90, 60};

        assertTrue(CutoutService.unsureShare(clean) < CutoutService.UNSURE_LIMIT);
        assertTrue(CutoutService.unsureShare(mushy) > CutoutService.UNSURE_LIMIT);
        assertEquals(0, CutoutService.unsureShare(new int[] {0, 0, 5}));
    }

    @Test
    void makesAHalfSeenPieceSolidAndClearsFaintBackground() {
        // One row: background the models barely noticed, a soft edge, then a piece they half believed in.
        int[] alpha = {5, 20, 40, 60, 90, 130, 255};

        CutoutService.solidify(alpha, alpha.length, 1);

        assertArrayEquals(new int[] {0, 0, 127, 255, 255, 255, 255}, alpha);
    }

    @Test
    void dropsASpeckFarFromThePieceButKeepsTheSecondShoe() {
        // 10 x 12: a big shoe on the left, a smaller second shoe on the right, one stray pixel between.
        int width = 12;
        int height = 10;
        int[] alpha = new int[width * height];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < 6; x++) alpha[y * width + x] = 255;      // 60 pixels
            if (y < 4) for (int x = 9; x < 12; x++) alpha[y * width + x] = 255; // 12 pixels
        }
        int speck = 7 * width + 8;
        alpha[speck] = 0;
        int[] expected = alpha.clone();
        alpha[speck] = 255; // 1 pixel: under 2% of the largest blob

        CutoutService.solidify(alpha, width, height);

        assertArrayEquals(expected, alpha);
    }

    @Test
    void dropsAFaintSmudgeEvenWhenItIsLarge() {
        // Left half: the piece. Right half, detached: a wide smudge that is only just above "background".
        int width = 10;
        int[] alpha = {255, 255, 255, 255, 0, 30, 30, 30, 30, 30};

        CutoutService.solidify(alpha, width, 1);

        assertArrayEquals(new int[] {255, 255, 255, 255, 0, 0, 0, 0, 0, 0}, alpha);
    }

    @Test
    void keepsAPairOfShoesButNotTheCornerOfTheNextPiece() {
        // 12 x 10 part of a photo. The pair's box is columns 0-8: two shoes of 18 and 15 pixels, and the
        // 4-pixel corner of a neighbouring piece that reaches into the box. Columns 9+ are another piece.
        int width = 12;
        int height = 10;
        int[] alpha = new int[width * height];
        for (int y = 0; y < 6; y++) for (int x = 0; x < 3; x++) alpha[y * width + x] = 255;   // shoe, 18
        for (int y = 0; y < 5; y++) for (int x = 4; x < 7; x++) alpha[y * width + x] = 255;   // shoe, 15
        for (int y = 8; y < 10; y++) for (int x = 7; x < 12; x++) alpha[y * width + x] = 255; // neighbour

        CutoutService.keepPiece(alpha, width, height, 0, 0, 9, height);

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                boolean shoe = (y < 6 && x < 3) || (y < 5 && x >= 4 && x < 7);
                assertEquals(shoe ? 255 : 0, alpha[y * width + x], "pixel " + x + "," + y);
            }
        }
    }

    @Test
    void aThingTouchingThePersonIsClearedAndAThinFingerStays() {
        int w = 400;
        int h = 400;
        int[] alpha = new int[w * h];
        fill(alpha, w, 50, 20, 200, 300, 255); // the person
        fill(alpha, w, 200, 100, 240, 106, 255); // a finger, thinner than what gets shrunk away
        fill(alpha, w, 150, 300, 154, 320, 255); // where the boot touches a foot
        fill(alpha, w, 130, 320, 210, 380, 255); // the boot
        fill(alpha, w, 300, 20, 360, 60, 40); // faint haze

        CutoutService.keepPerson(alpha, w, h);

        assertEquals(255, alpha[150 * w + 100]);
        assertEquals(255, alpha[103 * w + 235]);
        assertEquals(0, alpha[350 * w + 170]);
        assertEquals(0, alpha[40 * w + 330]);
    }

    private static void fill(int[] alpha, int width, int x0, int y0, int x1, int y1, int value) {
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                alpha[y * width + x] = value;
            }
        }
    }

    @Test
    void snipsAFaintStalkBetweenTwoShoesButKeepsBothShoes() {
        // 40 x 20: two solid shoes at the bottom, a thin streak running up between them.
        int width = 40;
        int height = 20;
        int[] alpha = new int[width * height];
        for (int y = 10; y < height; y++) {
            for (int x = 2; x < 18; x++) alpha[y * width + x] = 255;
            for (int x = 22; x < 38; x++) alpha[y * width + x] = 255;
        }
        for (int y = 0; y < 10; y++) alpha[y * width + 20] = 255; // the stalk
        alpha[10 * width + 19] = 255;
        alpha[10 * width + 20] = 255;
        alpha[10 * width + 21] = 255;

        CutoutService.snipStems(alpha, width, height, 2);

        assertEquals(0, alpha[3 * width + 20]);
        assertEquals(255, alpha[15 * width + 10]);
        assertEquals(255, alpha[15 * width + 30]);
    }

    @Test
    void dropsSkinAndHairAlongTheGapAtTheTopOfAWornPiece() {
        // 30 x 30 piece, grey; a gap at the top middle whose edge on the left is brown hair.
        int width = 30;
        int height = 30;
        int[] alpha = new int[width * height];
        int[] pixels = new int[width * height];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                boolean gap = y < 6 && x >= 12 && x < 20;
                alpha[y * width + x] = gap ? 0 : 255;
                pixels[y * width + x] = 0x808080;
            }
        }
        for (int y = 0; y < 6; y++) pixels[y * width + 11] = 0x8a5a2b; // hair, next to the gap

        CutoutService.tidyNeckline(alpha, pixels, width, height, 0, 0, width, height);

        assertEquals(0, alpha[2 * width + 11]);
        assertEquals(255, alpha[20 * width + 11]);
        assertEquals(255, alpha[2 * width + 5]);
    }

    @Test
    void leavesAPieceWithoutAGapAlone() {
        int width = 30;
        int height = 30;
        int[] alpha = new int[width * height];
        java.util.Arrays.fill(alpha, 255);
        int[] pixels = new int[width * height];
        java.util.Arrays.fill(pixels, 0x808080);

        CutoutService.tidyNeckline(alpha, pixels, width, height, 0, 0, width, height);

        for (int a : alpha) assertEquals(255, a);
    }
}
