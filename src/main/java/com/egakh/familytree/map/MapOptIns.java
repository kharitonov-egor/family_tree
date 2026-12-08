package com.egakh.familytree.map;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The owners who agreed to show their pets on the web map, one UUID per line in {@value #FILE_NAME} at the world's
 * root. It lives outside {@code familytree.dat}, so older Family Tree versions never see or drop it.
 */
public final class MapOptIns {
    public static final String FILE_NAME = "familytree-map-owners.txt";
    private static final List<String> HEADER = List.of(
            "# Players who ran /familytree map on. Their living pets show on the server's web map.",
            "# Delete a line to take a player's pets off the map. Family Tree reads this file at startup.");

    private final Path file;
    private final Move atomicMove;
    private final Set<UUID> owners = ConcurrentHashMap.newKeySet();

    interface Move {
        void move(Path from, Path to) throws IOException;
    }

    private static final Move ATOMIC =
            (from, to) -> Files.move(from, to, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);

    private MapOptIns(Path file, Move atomicMove) {
        this.file = file;
        this.atomicMove = atomicMove;
    }

    /** Lines that aren't UUIDs are skipped, and a missing file means nobody opted in. */
    public static MapOptIns load(Path file) throws IOException {
        return load(file, ATOMIC);
    }

    static MapOptIns load(Path file, Move atomicMove) throws IOException {
        MapOptIns optIns = new MapOptIns(file, atomicMove);
        if (!Files.exists(file)) return optIns;
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            String text = line.strip();
            if (text.isEmpty() || text.startsWith("#")) continue;
            try {
                optIns.owners.add(UUID.fromString(text));
            } catch (IllegalArgumentException notUuid) {
                // A hand-edited line that isn't a UUID opts nobody in.
            }
        }
        return optIns;
    }

    public static MapOptIns empty(Path file) {
        return new MapOptIns(file, ATOMIC);
    }

    public boolean contains(UUID owner) {
        return owner != null && owners.contains(owner);
    }

    public Set<UUID> owners() {
        return Set.copyOf(owners);
    }

    /** Returns whether the answer changed. The file is written before the change counts. */
    public synchronized boolean set(UUID owner, boolean shown) throws IOException {
        if (owners.contains(owner) == shown) return false;
        Set<UUID> next = new TreeSet<>(owners);
        if (shown) next.add(owner);
        else next.remove(owner);
        write(next);
        if (shown) owners.add(owner);
        else owners.remove(owner);
        return true;
    }

    private void write(Set<UUID> next) throws IOException {
        List<String> lines = new ArrayList<>(HEADER);
        for (UUID owner : next) lines.add(owner.toString());
        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) Files.createDirectories(parent);
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.write(temp, lines, StandardCharsets.UTF_8);
        try {
            atomicMove.move(temp, file);
        } catch (AtomicMoveNotSupportedException unsupported) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
