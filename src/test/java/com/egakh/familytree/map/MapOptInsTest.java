package com.egakh.familytree.map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MapOptInsTest {
    private static final UUID ALICE = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID BOB = UUID.fromString("00000000-0000-0000-0000-00000000000b");

    @TempDir Path temp;

    @Test void aMissingFileMeansNobodyOptedIn() throws Exception {
        MapOptIns optIns = MapOptIns.load(temp.resolve(MapOptIns.FILE_NAME));
        assertTrue(optIns.owners().isEmpty());
        assertFalse(Files.exists(temp.resolve(MapOptIns.FILE_NAME)));
    }

    @Test void choicesSurviveARestartAndOptingOutRemovesTheLine() throws Exception {
        Path file = temp.resolve("world").resolve(MapOptIns.FILE_NAME);
        MapOptIns optIns = MapOptIns.load(file);
        assertTrue(optIns.set(ALICE, true));
        assertTrue(optIns.set(BOB, true));
        assertFalse(optIns.set(BOB, true), "setting the same answer again changes nothing");
        assertEquals(Set.of(ALICE, BOB), MapOptIns.load(file).owners());
        assertTrue(optIns.set(ALICE, false));
        assertEquals(Set.of(BOB), MapOptIns.load(file).owners());
        assertFalse(Files.readString(file).contains(ALICE.toString()));
    }

    @Test void aFileSystemWithoutAtomicMovesStillSavesTheChoice() throws Exception {
        Path file = temp.resolve(MapOptIns.FILE_NAME);
        MapOptIns optIns = MapOptIns.load(file, (from, to) -> {
            throw new AtomicMoveNotSupportedException(from.toString(), to.toString(), "test");
        });
        assertTrue(optIns.set(ALICE, true));
        assertTrue(optIns.set(BOB, true));
        assertEquals(Set.of(ALICE, BOB), MapOptIns.load(file).owners());
        assertFalse(Files.exists(temp.resolve(MapOptIns.FILE_NAME + ".tmp")));
    }

    @Test void aFailedWriteKeepsTheEarlierChoice() throws Exception {
        Path file = temp.resolve(MapOptIns.FILE_NAME);
        MapOptIns optIns = MapOptIns.load(file, (from, to) -> {
            throw new java.io.IOException("disk full");
        });
        assertThrows(java.io.IOException.class, () -> optIns.set(ALICE, true));
        assertFalse(optIns.contains(ALICE));
    }

    @Test void handEditedLinesThatArentUuidsOptNobodyIn() throws Exception {
        Path file = temp.resolve(MapOptIns.FILE_NAME);
        Files.writeString(file, "# comment\nAlice\n\n  " + BOB + "  \nnot-a-uuid\n");
        assertEquals(Set.of(BOB), MapOptIns.load(file).owners());
    }
}
