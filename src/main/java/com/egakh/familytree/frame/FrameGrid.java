package com.egakh.familytree.frame;

/**
 * How a framed tree's maps sit on a wall. Tiles run left to right, top row first, as the viewer sees them. The
 * block the player clicks holds the bottom row's middle tile; with an even width the extra column is on the right.
 */
public final class FrameGrid {
    public static final int TILE = 128;
    public static final int TILE_BYTES = TILE * TILE;
    public static final int MAX_COLUMNS = 8;
    public static final int MAX_ROWS = 6;

    private FrameGrid() {}

    public static boolean valid(int columns, int rows) {
        return columns >= 1 && columns <= MAX_COLUMNS && rows >= 1 && rows <= MAX_ROWS;
    }

    /** Blocks to the viewer's right of the clicked block. Negative is left. */
    public static int right(int columns, int index) {
        return index % columns - (columns - 1) / 2;
    }

    /** Blocks above the clicked block. */
    public static int up(int columns, int rows, int index) {
        return rows - 1 - index / columns;
    }

    /** Cuts a picture stored row by row into tiles. Width and height must be multiples of {@link #TILE}. */
    public static byte[][] split(byte[] colors, int columns, int rows) {
        if (colors.length != columns * rows * TILE_BYTES) throw new IllegalArgumentException("Picture doesn't fill its tiles");
        byte[][] tiles = new byte[columns * rows][TILE_BYTES];
        int width = columns * TILE;
        for (int index = 0; index < tiles.length; index++) {
            int left = index % columns * TILE, top = index / columns * TILE;
            for (int y = 0; y < TILE; y++) System.arraycopy(colors, (top + y) * width + left, tiles[index], y * TILE, TILE);
        }
        return tiles;
    }

    /**
     * The whole picture on one map, for the item a player carries. It keeps its shape, and the rest of the map
     * takes the picture's most common color, which is its background.
     */
    public static byte[] preview(byte[][] tiles, int columns, int rows) {
        int width = columns * TILE, height = rows * TILE, scale = Math.max(columns, rows);
        int shownWidth = width / scale, shownHeight = height / scale;
        int left = (TILE - shownWidth) / 2, top = (TILE - shownHeight) / 2;
        byte[] preview = new byte[TILE_BYTES];
        java.util.Arrays.fill(preview, commonest(tiles));
        for (int y = 0; y < shownHeight; y++) {
            for (int x = 0; x < shownWidth; x++) {
                long red = 0, green = 0, blue = 0;
                for (int dy = 0; dy < scale; dy++) {
                    for (int dx = 0; dx < scale; dx++) {
                        int px = x * scale + dx, py = y * scale + dy;
                        int rgb = MapPalette.rgb(tiles[py / TILE * columns + px / TILE][py % TILE * TILE + px % TILE]);
                        red += rgb >> 16 & 0xFF;
                        green += rgb >> 8 & 0xFF;
                        blue += rgb & 0xFF;
                    }
                }
                int samples = scale * scale;
                preview[(top + y) * TILE + left + x] = MapPalette.nearest((int) (red / samples) << 16
                        | (int) (green / samples) << 8 | (int) (blue / samples));
            }
        }
        return preview;
    }

    private static byte commonest(byte[][] tiles) {
        int[] counts = new int[256];
        for (byte[] tile : tiles) for (byte color : tile) counts[color & 0xFF]++;
        int best = 0;
        for (int color = 1; color < counts.length; color++) if (counts[color] > counts[best]) best = color;
        return (byte) best;
    }
}
