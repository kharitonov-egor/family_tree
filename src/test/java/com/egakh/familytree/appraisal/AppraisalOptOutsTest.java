package com.egakh.familytree.appraisal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class AppraisalOptOutsTest {
    private static final UUID ALICE = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID BOB = UUID.fromString("00000000-0000-0000-0000-00000000000b");

    @TempDir Path world;

    private AppraisalOptOuts load() {
        return AppraisalOptOuts.load(world, (file, failure) -> fail(file + " could not be read", failure));
    }

    @Test void everyoneSeesTheLineUntilTheyTurnItOff() throws Exception {
        AppraisalOptOuts optOuts = load();
        assertFalse(optOuts.contains(ALICE));
        optOuts.set(ALICE, false);
        assertFalse(Files.exists(world.resolve(AppraisalOptOuts.FILE_NAME)), "the default choice writes nothing");
    }

    @Test void theChoiceSurvivesARestartUntilThePlayerTakesItBack() throws Exception {
        AppraisalOptOuts optOuts = load();
        optOuts.set(ALICE, true);
        optOuts.set(BOB, true);
        assertTrue(optOuts.contains(ALICE));
        optOuts.set(BOB, false);
        assertFalse(optOuts.contains(BOB));

        AppraisalOptOuts restarted = load();
        assertTrue(restarted.contains(ALICE));
        assertFalse(restarted.contains(BOB));
    }

    @Test void theServerSendsTheLineOnlyToPlayersWhoWantItMaySeeItAndDontAskThemselves() throws Exception {
        AppraisalOptOuts optOuts = load();
        optOuts.set(BOB, true);
        assertTrue(optOuts.showsLine(ALICE, false, () -> true));
        assertFalse(optOuts.showsLine(ALICE, false, () -> false));
        assertFalse(optOuts.showsLine(ALICE, true, () -> true));
        assertFalse(optOuts.showsLine(BOB, false, () -> true));
    }

    @Test void onlyItsOwnFileChanges() throws Exception {
        Path data = Files.createDirectories(world.resolve("data"));
        Files.writeString(data.resolve("familytree.dat"), "history");
        Files.writeString(world.resolve("familytree-map-owners.txt"), BOB + "\n");
        load().set(ALICE, true);
        assertEquals("history", Files.readString(data.resolve("familytree.dat")));
        assertEquals(BOB + "\n", Files.readString(world.resolve("familytree-map-owners.txt")));
        assertTrue(Files.readAllLines(world.resolve(AppraisalOptOuts.FILE_NAME)).contains(ALICE.toString()));
    }

    @Test void anUnreadableFileIsReportedAndNeverOverwritten() throws Exception {
        Path file = world.resolve(AppraisalOptOuts.FILE_NAME);
        byte[] notUtf8 = {(byte) 0xC3, (byte) 0x28};
        Files.write(file, notUtf8);
        List<Path> reported = new ArrayList<>();
        AppraisalOptOuts optOuts = AppraisalOptOuts.load(world, (path, failure) -> reported.add(path));
        assertEquals(List.of(file), reported);
        assertFalse(optOuts.contains(ALICE));
        assertThrows(IOException.class, () -> optOuts.set(ALICE, true));
        assertFalse(optOuts.contains(ALICE));
        assertArrayEquals(notUtf8, Files.readAllBytes(file));
    }
}
