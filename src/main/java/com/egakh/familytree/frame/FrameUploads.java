package com.egakh.familytree.frame;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Collects the tiles a client sends for one framed tree. A player has one upload at a time, so a new request
 * replaces an unfinished one, and the server never holds more than one full picture per player.
 */
public final class FrameUploads {
    public static final int MAX_TITLE = 64;

    public record Picture(int columns, int rows, String title, byte[][] tiles) {}

    public enum Status { WAITING, COMPLETE, INVALID }

    public record Outcome(Status status, Picture picture) {
        static final Outcome WAITING = new Outcome(Status.WAITING, null);
        static final Outcome INVALID = new Outcome(Status.INVALID, null);
    }

    private static final class Pending {
        final UUID request;
        final int columns, rows;
        final byte[][] tiles;
        int received;

        Pending(UUID request, int columns, int rows) {
            this.request = request;
            this.columns = columns;
            this.rows = rows;
            this.tiles = new byte[columns * rows][];
        }
    }

    private final Map<UUID, Pending> pending = new HashMap<>();
    private final Map<UUID, UUID> refused = new HashMap<>();

    /** True for the first tile of a request, the one moment the server can refuse it before the others arrive. */
    public boolean starts(UUID player, UUID request) {
        Pending upload = pending.get(player);
        return upload == null || !upload.request.equals(request);
    }

    /** Drops the player's upload and marks the request, so the server can skip the tiles still on their way. */
    public void refuse(UUID player, UUID request) {
        pending.remove(player);
        refused.put(player, request);
    }

    public boolean refused(UUID player, UUID request) {
        return request.equals(refused.get(player));
    }

    public Outcome accept(UUID player, UUID request, int columns, int rows, int index, String title, byte[] colors) {
        if (!FrameGrid.valid(columns, rows) || index < 0 || index >= columns * rows || title == null
                || title.length() > MAX_TITLE || colors == null || colors.length != FrameGrid.TILE_BYTES
                || !MapPalette.valid(colors)) {
            pending.remove(player);
            return Outcome.INVALID;
        }
        Pending upload = pending.get(player);
        if (upload == null || !upload.request.equals(request)) {
            upload = new Pending(request, columns, rows);
            pending.put(player, upload);
        } else if (upload.columns != columns || upload.rows != rows) {
            pending.remove(player);
            return Outcome.INVALID;
        }
        if (upload.tiles[index] == null) upload.received++;
        upload.tiles[index] = colors.clone();
        if (upload.received < upload.tiles.length) return Outcome.WAITING;
        pending.remove(player);
        return new Outcome(Status.COMPLETE, new Picture(columns, rows, cleanTitle(title), upload.tiles));
    }

    /** Control characters and the formatting sign would change how the item's name draws. */
    public static String cleanTitle(String title) {
        StringBuilder clean = new StringBuilder();
        title.codePoints().filter(point -> !Character.isISOControl(point) && point != 0x00A7).forEach(clean::appendCodePoint);
        return clean.toString().strip();
    }

    public void forget(UUID player) {
        pending.remove(player);
        refused.remove(player);
    }

    public void clear() {
        pending.clear();
        refused.clear();
    }
}
