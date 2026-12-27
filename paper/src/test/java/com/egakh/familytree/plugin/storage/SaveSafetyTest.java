package com.egakh.familytree.plugin.storage;

import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.data.HistoryWriter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** Review B1, m1, and m2 in the plugin. */
class SaveSafetyTest {
    private static final Logger LOGGER = Logger.getLogger("test");

    @TempDir Path temp;

    @Test void anUnreadableFileIsCopiedAndReportedButNeverWritten() throws IOException {
        StoreFiles files = StoreFiles.forLevel(temp, false);
        Files.createDirectories(files.file().getParent());
        byte[] truncated = Arrays.copyOf(fixtureBytes(), 64);
        Files.write(files.file(), truncated);

        FamilyTreeStore store = files.load(LOGGER);
        assertTrue(store.readOnly());
        assertFalse(store.dirty());
        assertEquals(files.file(), store.unreadableFile());
        assertEquals("data/familytree.dat", files.shown(store.unreadableFile()));
        assertArrayEquals(truncated, Files.readAllBytes(files.file()));
        List<Path> copies = copies(files.file());
        assertEquals(1, copies.size());
        assertArrayEquals(truncated, Files.readAllBytes(copies.get(0)));
        files.load(LOGGER);
        assertEquals(1, copies(files.file()).size());
    }

    @Test void aFailed26xImportWritesNoModernFileAndTheNextStartImports() throws IOException {
        Path legacy = temp.resolve("data/familytree.dat");
        Files.createDirectories(legacy.getParent());
        byte[] whole = fixtureBytes();
        Files.write(legacy, Arrays.copyOf(whole, whole.length / 2));
        StoreFiles modern = StoreFiles.forLevel(temp, true);

        FamilyTreeStore locked = modern.load(LOGGER);
        assertTrue(locked.readOnly());
        assertFalse(locked.dirty());
        assertEquals(legacy, locked.unreadableFile());
        assertFalse(Files.exists(modern.file()));

        Files.write(legacy, whole);
        FamilyTreeStore imported = modern.load(LOGGER);
        assertFalse(imported.readOnly());
        assertEquals(14, imported.all().size());
        assertTrue(imported.dirty());
    }

    @Test void anEmptyDataWrapperIsUnreadableRatherThanAnEmptyHistory() throws IOException {
        Nbt.Compound root = new Nbt.Compound();
        root.put("data", new Nbt.Compound());
        root.put("DataVersion", 3955);
        StoreFiles older = StoreFiles.forLevel(temp, false);
        Files.createDirectories(older.file().getParent());
        try (var out = Files.newOutputStream(older.file())) {
            Nbt.writeCompressed(root, out);
        }
        FamilyTreeStore existing = older.load(LOGGER);
        assertTrue(existing.readOnly());
        assertEquals(older.file(), existing.unreadableFile());

        StoreFiles modern = StoreFiles.forLevel(temp, true);
        FamilyTreeStore imported = modern.load(LOGGER);
        assertTrue(imported.readOnly());
        assertFalse(imported.dirty());
        assertFalse(Files.exists(modern.file()));
    }

    @Test void aCutOffFileLoadsTheSaveBeforeItAndTheNextSaveRepairsIt() throws IOException {
        StoreFiles files = StoreFiles.forLevel(temp, false);
        Path previous = HistoryWriter.previous(files.file());
        Files.createDirectories(previous.getParent());
        Files.write(previous, fixtureBytes());
        byte[] truncated = Arrays.copyOf(fixtureBytes(), 64);
        Files.write(files.file(), truncated);

        FamilyTreeStore store = files.load(LOGGER);
        assertEquals(14, store.all().size());
        assertFalse(store.readOnly());
        assertTrue(store.dirty());
        assertArrayEquals(truncated, Files.readAllBytes(copies(files.file()).get(0)));

        save(files, store);
        assertEquals(14, files.load(LOGGER).all().size());
        assertFalse(files.load(LOGGER).fromPreviousSave());
        assertArrayEquals(fixtureBytes(), Files.readAllBytes(previous), "the broken file did not replace the good one");
    }

    @Test void onlyACutOffFileFallsBackToTheSaveBeforeIt() throws IOException {
        StoreFiles files = StoreFiles.forLevel(temp, false);
        Path previous = HistoryWriter.previous(files.file());
        Files.createDirectories(previous.getParent());
        Files.write(previous, fixtureBytes());
        assertTrue(files.load(LOGGER).all().isEmpty(), "a missing file is a new world");

        Nbt.Compound newer = new Nbt.Compound();
        newer.put("data_version", 2);
        Nbt.Compound root = new Nbt.Compound();
        root.put("data", newer);
        try (var out = Files.newOutputStream(files.file())) {
            Nbt.writeCompressed(root, out);
        }
        assertTrue(files.load(LOGGER).readOnly(), "a newer version's file is never replaced by an older save");

        Files.write(previous, new byte[]{1, 2, 3});
        Files.write(files.file(), new byte[]{1, 2, 3});
        assertTrue(files.load(LOGGER).readOnly());
    }

    @Test void changesAfterASaveStartedDoNotReachIt() throws IOException {
        StoreFiles files = StoreFiles.forLevel(temp, false);
        FamilyTreeStore store = FamilyTreeStore.empty();
        UUID id = new UUID(1, 2);
        store.put(new AnimalRecord(id, "minecraft:wolf", "Rex", false, null, null,
                1, 2, false, null, null, null, null, null, null, null));
        FamilyTreeStore.Snapshot history = store.snapshot();
        store.update(id, record -> record.rename("Max", false));
        store.removeAll(List.of(id));
        Files.createDirectories(files.file().getParent());
        Files.write(files.file(), StoreFiles.encode(history, 3955));
        assertEquals("Rex", files.load(LOGGER).get(id).name());
    }

    static void save(StoreFiles files, FamilyTreeStore store) {
        HistoryWriter writer = new HistoryWriter(files.file(), !store.fromPreviousSave());
        FamilyTreeStore.Snapshot history = store.snapshot();
        writer.save(() -> StoreFiles.encode(history, 3955));
        HistoryWriter.awaitAll();
        assertFalse(writer.failed());
    }

    private byte[] fixtureBytes() throws IOException {
        try (InputStream in = getClass().getResourceAsStream("/fixtures/mod-1.21.11.dat")) {
            return in.readAllBytes();
        }
    }

    private static List<Path> copies(Path file) throws IOException {
        try (Stream<Path> siblings = Files.list(file.getParent())) {
            return siblings.filter(path -> path.getFileName().toString().startsWith("familytree.dat.unreadable-")).toList();
        }
    }
}
