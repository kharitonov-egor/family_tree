package com.egakh.familytree.map;

import com.egakh.familytree.util.UuidFile;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The owners who agreed to show their pets on the web map, one UUID per line in {@value #FILE_NAME} at the world's
 * root.
 */
public final class MapOptIns {
    public static final String FILE_NAME = "familytree-map-owners.txt";
    private static final List<String> HEADER = List.of(
            "# Players who ran /familytree map on. Their living pets show on the server's web map.",
            "# Delete a line to take a player's pets off the map. Family Tree reads this file at startup.");

    private final UuidFile file;

    private MapOptIns(UuidFile file) {
        this.file = file;
    }

    /** Lines that aren't UUIDs are skipped, and a missing file means nobody opted in. */
    public static MapOptIns load(Path file) throws IOException {
        return load(file, UuidFile.ATOMIC);
    }

    static MapOptIns load(Path file, UuidFile.Move atomicMove) throws IOException {
        return new MapOptIns(UuidFile.load(file, HEADER, atomicMove));
    }

    public static MapOptIns empty(Path file) {
        return new MapOptIns(new UuidFile(file, HEADER));
    }

    public boolean contains(UUID owner) {
        return file.contains(owner);
    }

    public Set<UUID> owners() {
        return file.players();
    }

    /** Returns whether the answer changed. The file is written before the change counts. */
    public boolean set(UUID owner, boolean shown) throws IOException {
        return file.set(owner, shown);
    }
}
