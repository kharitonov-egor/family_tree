package com.egakh.familytree.frame;

/**
 * What a framed tree's map items carry, so any one of them can rebuild the whole picture. {@code maps} are map
 * numbers in tile order and {@code preview} is the map the carried item shows. {@code index} is the tile a map in an
 * item frame shows, or {@link #KIT} for the item a player carries.
 */
public record FrameData(int columns, int rows, int index, int preview, int[] maps, String title) {
    public static final int KIT = -1;
    private static final String VERSION = "1";

    public boolean kit() {
        return index == KIT;
    }

    public FrameData tile(int tile) {
        return new FrameData(columns, rows, tile, preview, maps, title);
    }

    public FrameData asKit() {
        return tile(KIT);
    }

    /** The map number this item shows. */
    public int map() {
        return kit() ? preview : maps[index];
    }

    public boolean samePicture(FrameData other) {
        return columns == other.columns && rows == other.rows && java.util.Arrays.equals(maps, other.maps);
    }

    /** The title comes last, so it may contain the separator. */
    public String encode() {
        StringBuilder text = new StringBuilder(VERSION).append('|').append(columns).append('|').append(rows)
                .append('|').append(index).append('|').append(preview).append('|');
        for (int i = 0; i < maps.length; i++) text.append(i == 0 ? "" : ",").append(maps[i]);
        return text.append('|').append(title).toString();
    }

    /** Null for text another version wrote or a player edited into something unusable. */
    public static FrameData parse(String text) {
        if (text == null || text.isEmpty()) return null;
        String[] parts = text.split("\\|", 7);
        if (parts.length != 7 || !parts[0].equals(VERSION)) return null;
        try {
            int columns = Integer.parseInt(parts[1]), rows = Integer.parseInt(parts[2]);
            int index = Integer.parseInt(parts[3]), preview = Integer.parseInt(parts[4]);
            if (!FrameGrid.valid(columns, rows) || index < KIT || index >= columns * rows) return null;
            String[] numbers = parts[5].split(",");
            if (numbers.length != columns * rows) return null;
            int[] maps = new int[numbers.length];
            for (int i = 0; i < maps.length; i++) maps[i] = Integer.parseInt(numbers[i]);
            return new FrameData(columns, rows, index, preview, maps, parts[6]);
        } catch (NumberFormatException malformed) {
            return null;
        }
    }
}
