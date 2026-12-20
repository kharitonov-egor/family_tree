package com.egakh.familytree.client.export;

import com.egakh.familytree.client.screen.TreeLayout;
import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.frame.FrameGrid;
import com.egakh.familytree.frame.MapPalette;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class FramedTreeImageTest {
    private static AnimalRecord pet(String name, AnimalRecord a, AnimalRecord b) {
        return new AnimalRecord(UUID.randomUUID(), "minecraft:wolf", name, false,
                a == null ? null : a.id(), b == null ? null : b.id(), 1, 1000, false, null, null,
                UUID.randomUUID(), "PRIVATE OWNER", "minecraft:pale",
                new AnimalRecord.LastSeen(100, 64, 200, "minecraft:overworld", 5), null);
    }

    private static TreeImageExporter.Picture picture(List<AnimalRecord> pets) {
        Map<UUID, AnimalRecord> records = new LinkedHashMap<>();
        for (AnimalRecord pet : pets) records.put(pet.id(), pet);
        Map<UUID, List<UUID>> children = new HashMap<>();
        for (AnimalRecord pet : pets) {
            if (pet.parentA() != null) children.computeIfAbsent(pet.parentA(), id -> new ArrayList<>()).add(pet.id());
            if (pet.parentB() != null) children.computeIfAbsent(pet.parentB(), id -> new ArrayList<>()).add(pet.id());
        }
        BufferedImage face = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) face.setRGB(x, y, 0xFFFF0000);
        return TreeImageExporter.prepare(TreeLayout.layoutForest(new ArrayList<>(records.keySet()), records, children),
                "Clover's family", "Family Tree", pet -> "Wolf", pet -> "Died on day 82", pet -> face, pet -> List.of(),
                pet -> false, null);
    }

    @Test void aSinglePetFitsOnTwoMapsAndAFamilyFillsWholeMaps() {
        AnimalRecord moss = pet("Moss", null, null), fern = pet("Fern", null, null);
        AnimalRecord willow = pet("Willow", moss, fern), cedar = pet("Cedar", null, null);
        AnimalRecord clover = pet("Clover", willow, cedar);
        assertArrayEquals(new int[]{2, 1}, FramedTreeImage.size(picture(List.of(clover))));
        TreeImageExporter.Picture family = picture(List.of(moss, fern, willow, cedar, clover));
        int[] size = FramedTreeImage.size(family);
        assertTrue(FramedTreeImage.fits(family));
        BufferedImage image = FramedTreeImage.draw(family);
        assertEquals(size[0] * FrameGrid.TILE, image.getWidth());
        assertEquals(size[1] * FrameGrid.TILE, image.getHeight());
        FramedTreeImage.Tiles tiles = FramedTreeImage.tiles(family);
        assertEquals(size[0], tiles.columns());
        assertEquals(size[1], tiles.rows());
        assertEquals(size[0] * size[1], tiles.tiles().length);
        boolean portrait = false;
        for (byte[] tile : tiles.tiles()) {
            assertEquals(FrameGrid.TILE_BYTES, tile.length);
            assertTrue(MapPalette.valid(tile));
            for (byte color : tile) {
                assertTrue((color & 0xFF) >= 4, "a transparent pixel would show the map's paper");
                portrait |= color == MapPalette.nearest(0xFF0000);
            }
        }
        assertTrue(portrait, "portraits are drawn on the cards");
        assertEquals(tiles.tiles()[0][0], tiles.tiles()[tiles.tiles().length - 1][FrameGrid.TILE_BYTES - 1],
                "the frame runs around the whole picture");
    }

    @Test void aTreeWiderThanTheWallLimitIsRefusedBeforeDrawing() {
        List<AnimalRecord> pets = new ArrayList<>();
        for (int i = 0; i < 40; i++) pets.add(pet("Pet " + i, null, null));
        TreeImageExporter.Picture wide = picture(pets);
        int[] size = FramedTreeImage.size(wide);
        assertTrue(size[0] > FrameGrid.MAX_COLUMNS, "40 cards side by side need " + size[0] + " maps");
        assertFalse(FramedTreeImage.fits(wide));
        assertThrows(IllegalArgumentException.class, () -> FramedTreeImage.draw(wide));
    }
}
