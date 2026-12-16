package com.egakh.familytree.util;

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
 * Players who made a choice, one UUID per line in a text file at the world's root. It lives outside
 * {@code familytree.dat}, so older Family Tree versions never see or drop it.
 */
public final class UuidFile {
    private final Path file;
    private final List<String> header;
    private final Move atomicMove;
    private final Set<UUID> players = ConcurrentHashMap.newKeySet();

    public interface Move {
        void move(Path from, Path to) throws IOException;
    }

    public static final Move ATOMIC =
            (from, to) -> Files.move(from, to, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);

    /** An empty list that reads nothing. {@code header} holds the comment lines written above the UUIDs. */
    public UuidFile(Path file, List<String> header) {
        this(file, header, ATOMIC);
    }

    private UuidFile(Path file, List<String> header, Move atomicMove) {
        this.file = file;
        this.header = List.copyOf(header);
        this.atomicMove = atomicMove;
    }

    /** Lines that aren't UUIDs are skipped, and a missing file lists nobody. */
    public static UuidFile load(Path file, List<String> header, Move atomicMove) throws IOException {
        UuidFile loaded = new UuidFile(file, header, atomicMove);
        if (!Files.exists(file)) return loaded;
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            String text = line.strip();
            if (text.isEmpty() || text.startsWith("#")) continue;
            try {
                loaded.players.add(UUID.fromString(text));
            } catch (IllegalArgumentException notUuid) {
                // A hand-edited line that isn't a UUID names nobody.
            }
        }
        return loaded;
    }

    public boolean contains(UUID player) {
        return player != null && players.contains(player);
    }

    public Set<UUID> players() {
        return Set.copyOf(players);
    }

    /** Returns whether the list changed. The file is written before the change counts. */
    public synchronized boolean set(UUID player, boolean listed) throws IOException {
        if (players.contains(player) == listed) return false;
        Set<UUID> next = new TreeSet<>(players);
        if (listed) next.add(player);
        else next.remove(player);
        write(next);
        if (listed) players.add(player);
        else players.remove(player);
        return true;
    }

    private void write(Set<UUID> next) throws IOException {
        List<String> lines = new ArrayList<>(header);
        for (UUID player : next) lines.add(player.toString());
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
