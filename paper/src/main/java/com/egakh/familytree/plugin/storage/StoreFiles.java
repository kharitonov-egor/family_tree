package com.egakh.familytree.plugin.storage;

import com.egakh.familytree.data.BackupFiles;
import com.egakh.familytree.data.HistoryWriter;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Finds and reads {@code familytree.dat} where the mod keeps it, so a world keeps its history when it moves
 * between the mod and the plugin. Minecraft 1.20.1 to 1.21.11 use the overworld's {@code data/familytree.dat}.
 * 26.x worlds use {@code dimensions/minecraft/overworld/data/familytree/familytree.dat} and import the older file once.
 */
public final class StoreFiles {
    private final Path levelRoot;
    private final Path file;
    private final Path legacy;

    private StoreFiles(Path levelRoot, Path file, Path legacy) {
        this.levelRoot = levelRoot;
        this.file = file;
        this.legacy = legacy;
    }

    /** {@code dimensionFolders} is true for worlds in the 26.x layout. */
    public static StoreFiles forLevel(Path levelRoot, boolean dimensionFolders) {
        Path older = levelRoot.resolve("data").resolve("familytree.dat");
        if (!dimensionFolders) return new StoreFiles(levelRoot, older, null);
        Path modern = levelRoot.resolve("dimensions").resolve("minecraft").resolve("overworld")
                .resolve("data").resolve("familytree").resolve("familytree.dat");
        return new StoreFiles(levelRoot, modern, older);
    }

    public Path file() { return file; }

    /** A path inside the world as players see it in chat, with forward slashes. */
    public String shown(Path path) {
        Path world = levelRoot.toAbsolutePath().normalize(), absolute = path.toAbsolutePath().normalize();
        return (absolute.startsWith(world) ? world.relativize(absolute) : absolute).toString().replace('\\', '/');
    }

    public Path backups() { return levelRoot.resolve("familytree-backups"); }

    /**
     * A file that is cut off falls back to the save before it. When that fails too, or the file can't be opened, the
     * store is locked, so the file is never overwritten. A 26.x world whose older file can't be
     * imported is locked too and writes no modern file, so the next start tries the import again.
     */
    public FamilyTreeStore load(Logger logger) {
        if (Files.exists(file)) {
            try {
                return readOrPrevious(file, logger);
            } catch (IOException | RuntimeException failure) {
                return unreadable(file, logger, failure);
            }
        }
        if (legacy != null && Files.exists(legacy)) {
            try {
                FamilyTreeStore imported = readOrPrevious(legacy, logger);
                if (imported.fromPreviousSave()) return imported;
                Path backup = legacy.resolveSibling("familytree.dat.migration-backup");
                if (!Files.exists(backup)) HistoryWriter.copy(legacy, backup);
                if (imported.readOnly()) {
                    logger.severe("Family Tree did not import " + legacy + ". The 26.x history file will not be created until the older file can be imported.");
                    return imported;
                }
                imported.markDirty();
                logger.info("Imported legacy Family Tree data. Original file preserved at " + backup);
                return imported;
            } catch (IOException | RuntimeException failure) {
                return unreadable(legacy, logger, failure);
            }
        }
        return FamilyTreeStore.empty();
    }

    private static FamilyTreeStore readOrPrevious(Path source, Logger logger) throws IOException {
        byte[] bytes = Files.readAllBytes(source);
        Object data;
        try {
            data = dataOf(bytes, source);
        } catch (IOException | RuntimeException broken) {
            FamilyTreeStore previous = previousSave(source, broken, logger);
            if (previous == null) throw broken;
            return previous;
        }
        return FamilyTreeStore.decode(data, logger);
    }

    /**
     * The save before {@code source}, or null when it can't be used. Only for a file whose bytes were read and make no
     * sense: one that is busy or from a newer version may hold more than the save before it, so it stays locked.
     */
    private static FamilyTreeStore previousSave(Path source, Exception broken, Logger logger) {
        Path previous = HistoryWriter.previous(source);
        if (!Files.exists(previous)) return null;
        Path copy = BackupFiles.keepUnreadable(source, LocalDateTime.now());
        if (copy == null) return null;
        try {
            FamilyTreeStore store = FamilyTreeStore.decode(dataOf(Files.readAllBytes(previous), previous), logger);
            if (store.readOnly()) return null;
            store.readFromPreviousSave();
            logger.log(Level.SEVERE, "Could not read Family Tree history at " + source + ", so " + store.all().size()
                    + " pets were loaded from the save before it, " + previous + ", written " + Files.getLastModifiedTime(previous)
                    + ". Later changes are missing. The broken file is kept at " + copy + ".", broken);
            return store;
        } catch (IOException | RuntimeException alsoBroken) {
            broken.addSuppressed(alsoBroken);
            return null;
        }
    }

    private static FamilyTreeStore unreadable(Path file, Logger logger, Exception failure) {
        Path copy = BackupFiles.keepUnreadable(file, LocalDateTime.now());
        logger.log(Level.SEVERE, "Could not read Family Tree history at " + file
                + ". Tracking and edits are disabled until it is repaired or restored, and the file will not be overwritten. "
                + (copy == null ? "Copying it failed." : "A copy is at " + copy + "."), failure);
        return FamilyTreeStore.unreadable(file);
    }

    public static byte[] encode(FamilyTreeStore.Snapshot history, int dataVersion) throws IOException {
        Nbt.Compound root = new Nbt.Compound();
        root.put("data", history.encodeData());
        root.put("DataVersion", dataVersion);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        Nbt.writeCompressed(root, bytes);
        return bytes.toByteArray();
    }

    /** Minecraft keeps saved data under {@code data}. A file holding the records directly is read as it is. */
    private static Object dataOf(byte[] bytes, Path path) throws IOException {
        Nbt.Compound root = Nbt.readCompressed(new ByteArrayInputStream(bytes));
        Object data = root.has("records") || root.has("data_version") ? root : root.get("data");
        if (data == null || data instanceof Nbt.Compound compound && !compound.has("records") && !compound.has("data_version"))
            throw new IOException("No Family Tree records in " + path);
        return data;
    }
}
