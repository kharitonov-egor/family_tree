package com.egakh.familytree.frame;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FrameDataTest {
    private static final FrameData KIT = new FrameData(2, 2, FrameData.KIT, 9, new int[]{5, 6, 7, 8}, "Fern | her family");

    @Test void theTextOnAnItemRebuildsTheWholePicture() {
        assertEquals("1|2|2|-1|9|5,6,7,8|Fern | her family", KIT.encode());
        FrameData read = FrameData.parse(KIT.encode());
        assertTrue(read.kit());
        assertEquals(9, read.map());
        assertEquals("Fern | her family", read.title());
        assertArrayEquals(new int[]{5, 6, 7, 8}, read.maps());
        FrameData tile = FrameData.parse(KIT.tile(2).encode());
        assertFalse(tile.kit());
        assertEquals(7, tile.map(), "a tile shows its own map");
        assertTrue(tile.samePicture(KIT));
        assertEquals(KIT.encode(), tile.asKit().encode());
        assertEquals("", FrameData.parse(new FrameData(1, 1, 0, 2, new int[]{1}, "").encode()).title());
    }

    @Test void tilesOfAnotherPictureDontMatch() {
        assertFalse(KIT.samePicture(new FrameData(2, 2, 0, 9, new int[]{5, 6, 7, 80}, "Fern | her family")));
        assertFalse(KIT.samePicture(new FrameData(4, 1, 0, 9, new int[]{5, 6, 7, 8}, "Fern | her family")));
    }

    @Test void unusableTextIsNotAFramedTree() {
        for (String text : new String[]{null, "", "1", "2|2|2|-1|9|5,6,7,8|x", "1|2|2|-1|9|5,6,7|x", "1|2|2|4|9|5,6,7,8|x",
                "1|2|2|-2|9|5,6,7,8|x", "1|9|9|-1|9|5|x", "1|2|2|-1|nine|5,6,7,8|x", "1|2|2|-1|9|5,6,,8|x", "1|2|2|-1|9|5,6,7,8"})
            assertNull(FrameData.parse(text), String.valueOf(text));
    }
}
