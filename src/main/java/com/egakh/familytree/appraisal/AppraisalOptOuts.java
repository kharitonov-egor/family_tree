package com.egakh.familytree.appraisal;

import com.egakh.familytree.util.UuidFile;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;

/**
 * The players who ran {@code /familytree appraise off}, one UUID per line in {@value #FILE_NAME} at the world's root.
 * Everyone else keeps the line, so a server where nobody used the command has no file.
 */
public final class AppraisalOptOuts {
    public static final String FILE_NAME = "familytree-appraisal-off.txt";
    private static final List<String> HEADER = List.of(
            "# Players who ran /familytree appraise off. Their action bar shows no mount stats.",
            "# Delete a line to show a player mount stats again. Family Tree reads this file at startup.");

    private final UuidFile players;

    private AppraisalOptOuts(UuidFile players) {
        this.players = players;
    }

    /**
     * Reads the file in the world's root folder. When that fails, {@code unreadable} gets the file and the reason,
     * nobody counts as opted out, and {@link #set} refuses to write over the file.
     */
    public static AppraisalOptOuts load(Path worldRoot, BiConsumer<Path, Exception> unreadable) {
        Path file = worldRoot.resolve(FILE_NAME);
        try {
            return new AppraisalOptOuts(UuidFile.load(file, HEADER, UuidFile.ATOMIC));
        } catch (IOException | RuntimeException failure) {
            unreadable.accept(file, failure);
            return new AppraisalOptOuts(null);
        }
    }

    public boolean contains(UUID player) {
        return players != null && players.contains(player);
    }

    /** Whether the server sends this player the line. {@code clientAsks} is a client that asks for the stats itself. */
    public boolean showsLine(UUID player, boolean clientAsks, BooleanSupplier allowed) {
        return !clientAsks && !contains(player) && allowed.getAsBoolean();
    }

    /** Throws when the file can't be written, and the player's earlier choice stays. */
    public void set(UUID player, boolean off) throws IOException {
        if (players == null) throw new IOException(FILE_NAME + " could not be read at startup");
        players.set(player, off);
    }
}
