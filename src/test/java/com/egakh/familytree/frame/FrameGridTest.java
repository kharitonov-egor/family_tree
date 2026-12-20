package com.egakh.familytree.frame;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class FrameGridTest {
    @Test void sizeLimitsAreInclusive() {
        assertTrue(FrameGrid.valid(1, 1));
        assertTrue(FrameGrid.valid(FrameGrid.MAX_COLUMNS, FrameGrid.MAX_ROWS));
        assertFalse(FrameGrid.valid(0, 1));
        assertFalse(FrameGrid.valid(FrameGrid.MAX_COLUMNS + 1, 1));
        assertFalse(FrameGrid.valid(1, FrameGrid.MAX_ROWS + 1));
    }

    @Test void theClickedBlockHoldsTheBottomRowsMiddleTile() {
        assertEquals(0, FrameGrid.right(3, 7));
        assertEquals(0, FrameGrid.up(3, 3, 7));
        assertEquals(-1, FrameGrid.right(3, 0));
        assertEquals(2, FrameGrid.up(3, 3, 0));
        assertEquals(1, FrameGrid.right(3, 8));
        assertEquals(-1, FrameGrid.right(4, 0), "an even width puts the extra column on the right");
        assertEquals(2, FrameGrid.right(4, 3));
        assertEquals(0, FrameGrid.right(1, 0));
    }

    @Test void shiftsStartAtTheClickedSpotAndGoDownBeforeSideways() {
        List<int[]> shifts = FrameGrid.shifts(3, 3);
        assertArrayEquals(new int[]{0, 0}, shifts.get(0));
        assertArrayEquals(new int[]{0, -1}, shifts.get(1));
        assertArrayEquals(new int[]{-1, 0}, shifts.get(2));
        assertArrayEquals(new int[]{1, 0}, shifts.get(3));
        assertArrayEquals(new int[]{0, -2}, shifts.get(4));
        assertEquals(9, shifts.size());
        assertEquals(List.of("0,0"), FrameGrid.shifts(1, 1).stream().map(s -> s[0] + "," + s[1]).toList());
        assertEquals(List.of("0,0", "-1,0"), FrameGrid.shifts(2, 1).stream().map(s -> s[0] + "," + s[1]).toList(),
                "a two-wide tree covers the clicked block and the one to its right, so it can only move left");
    }

    @Test void everyShiftKeepsTheClickedBlockUnderTheTree() {
        for (int columns = 1; columns <= FrameGrid.MAX_COLUMNS; columns++) {
            for (int rows = 1; rows <= FrameGrid.MAX_ROWS; rows++) {
                Set<String> seen = new HashSet<>();
                for (int[] shift : FrameGrid.shifts(columns, rows)) {
                    assertTrue(seen.add(shift[0] + "," + shift[1]));
                    assertTrue(Math.abs(shift[0]) <= FrameGrid.MAX_SHIFT && shift[1] <= 0 && shift[1] >= -FrameGrid.MAX_SHIFT);
                    boolean covered = false;
                    for (int index = 0; index < columns * rows; index++) {
                        covered |= shift[0] + FrameGrid.right(columns, index) == 0 && shift[1] + FrameGrid.up(columns, rows, index) == 0;
                    }
                    assertTrue(covered, columns + "x" + rows + " shifted by " + shift[0] + "," + shift[1]);
                }
            }
        }
    }

    @Test void everyTileGetsItsOwnBlock() {
        for (int columns = 1; columns <= FrameGrid.MAX_COLUMNS; columns++) {
            for (int rows = 1; rows <= FrameGrid.MAX_ROWS; rows++) {
                Set<String> blocks = new HashSet<>();
                for (int index = 0; index < columns * rows; index++) {
                    int up = FrameGrid.up(columns, rows, index);
                    assertTrue(up >= 0 && up < rows);
                    assertTrue(blocks.add(FrameGrid.right(columns, index) + "," + up));
                }
            }
        }
    }

    @Test void splitCutsRowsIntoTilesLeftToRightAndTopFirst() {
        int columns = 2, rows = 2, width = columns * FrameGrid.TILE;
        byte[] picture = new byte[columns * rows * FrameGrid.TILE_BYTES];
        for (int y = 0; y < rows * FrameGrid.TILE; y++)
            for (int x = 0; x < width; x++)
                picture[y * width + x] = (byte) (4 + y / FrameGrid.TILE * columns + x / FrameGrid.TILE);
        byte[][] tiles = FrameGrid.split(picture, columns, rows);
        assertEquals(4, tiles.length);
        for (int index = 0; index < tiles.length; index++) {
            assertEquals(FrameGrid.TILE_BYTES, tiles[index].length);
            for (byte color : tiles[index]) assertEquals(4 + index, color);
        }
        picture[FrameGrid.TILE * width + 3] = 40;
        assertEquals(40, FrameGrid.split(picture, columns, rows)[2][3], "the first pixel row of the second tile row");
        assertThrows(IllegalArgumentException.class, () -> FrameGrid.split(new byte[5], columns, rows));
    }

    @Test void thePreviewKeepsThePicturesShapeOnOneMap() {
        byte background = MapPalette.nearest(0x101820), ink = MapPalette.nearest(0xFFFFFF);
        byte[][] tiles = new byte[4][FrameGrid.TILE_BYTES];
        for (byte[] tile : tiles) java.util.Arrays.fill(tile, background);
        for (int y = 0; y < FrameGrid.TILE; y++) for (int x = 0; x < 8; x++) tiles[0][y * FrameGrid.TILE + x] = ink;
        byte[] preview = FrameGrid.preview(tiles, 4, 1);
        assertEquals(FrameGrid.TILE_BYTES, preview.length);
        int top = (FrameGrid.TILE - FrameGrid.TILE / 4) / 2;
        assertEquals(background, preview[0], "the band above a wide picture takes the background");
        assertEquals(ink, preview[top * FrameGrid.TILE], "the picture's left edge, scaled down four times");
        assertEquals(ink, preview[top * FrameGrid.TILE + 1]);
        assertEquals(background, preview[top * FrameGrid.TILE + 2]);
        assertEquals(background, preview[(top + FrameGrid.TILE / 4) * FrameGrid.TILE], "below the picture");
    }
}
