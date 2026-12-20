package com.egakh.familytree.frame;

import net.minecraft.world.level.material.MapColor;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MapPaletteTest {
    /** The client draws with this table and the game draws the map, so a color that differs would shift on the wall. */
    @Test void baseColorsAndShadesMatchTheGameOnThisVersion() {
        for (int id = 0; id < MapPalette.BASE_COLORS; id++)
            assertEquals(MapColor.byId(id).col, MapPalette.base(id), "base color " + id);
        for (int shade = 0; shade < 4; shade++) {
            int modifier = MapColor.Brightness.byId(shade).modifier;
            int white = MapPalette.rgb((byte) (8 * 4 + shade));
            assertEquals(255 * modifier / 255, white & 0xFF, "shade " + shade);
        }
    }

    @Test void everyOpaqueColorMapsToItself() {
        for (int color = 4; color < MapPalette.COLORS; color++) {
            int rgb = MapPalette.rgb((byte) color);
            assertEquals(rgb, MapPalette.rgb(MapPalette.nearest(rgb)), "color " + color);
        }
    }

    @Test void drawingNeverUsesTheTransparentColors() {
        int[] pixels = {0x000000, 0xFFFFFF, 0x101820, 0x284351, 0xD8B671, 0xFF00FF, 0xFF123456};
        for (byte color : MapPalette.quantize(pixels)) assertTrue((color & 0xFF) >= 4, "color " + (color & 0xFF));
        assertEquals(MapPalette.nearest(0x123456), MapPalette.quantize(pixels)[6], "alpha is ignored");
    }

    @Test void onlyColorsTheGameKnowsAreValid() {
        assertTrue(MapPalette.valid(new byte[]{0, 4, (byte) (MapPalette.COLORS - 1)}));
        assertFalse(MapPalette.valid(new byte[]{4, (byte) MapPalette.COLORS}));
        assertFalse(MapPalette.valid(new byte[]{(byte) 255}));
    }
}
