package com.mixyn.outfit;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ColorMarksTest {

    @Test
    void onlyPaletteColorsStayMarked() {
        assertEquals("[[NAVY|темно-синя]] спідниця, teal top, [[LIGHT_BLUE|sky]]",
                ColorMarks.check("[[navy|темно-синя]] спідниця, [[TEAL|teal]] top, [[Light Blue|sky]]"));
    }

    @Test
    void anOlderAppGetsPlainWords() {
        assertEquals("A navy skirt and a red $1 top",
                ColorMarks.strip("A [[NAVY|navy]] skirt and a [[RED|red $1]] top"));
    }

    @Test
    void aLongReplyNeverEndsInHalfAMark() {
        String reply = "Wear [[NAVY|navy]] today";
        for (int max = 6; max < 17; max++) {
            assertEquals("Wear…", ColorMarks.cut(reply, max), "cut at " + max);
        }
        assertEquals("Wear [[NAVY|navy]]…", ColorMarks.cut(reply, 18));
        assertEquals(reply, ColorMarks.cut(reply, 100));
    }
}
