package com.egakh.familytree.data;

import org.apache.logging.log4j.LoggingException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class HistoryWriterTest {
    @TempDir Path world;

    @Test void stoppingWaitsForTheQueuedSaveAndKeepsTheOneBefore() throws Exception {
        Path file = world.resolve("data/familytree.dat");
        HistoryWriter writer = new HistoryWriter(file, true);
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch slowDisk = new CountDownLatch(1);
        writer.save(() -> {
            started.countDown();
            slowDisk.await();
            return "first".getBytes();
        });
        started.await();
        writer.save(() -> "replaced while waiting".getBytes());
        writer.save(() -> "last".getBytes());
        slowDisk.countDown();
        HistoryWriter.awaitAll();
        assertEquals("last", Files.readString(file));
        assertEquals("first", Files.readString(HistoryWriter.previous(file)));
        assertEquals(List.of("familytree.dat", "familytree.dat_old"), names(file));
    }

    @Test void aFailedWriteLeavesTheFileAndIsReportedUntilOneSucceeds() throws IOException {
        Path file = write("familytree.dat", "whole");
        HistoryWriter writer = new HistoryWriter(file, true);
        Path inTheWay = Files.createDirectory(world.resolve("familytree.dat.tmp"));
        writer.save(() -> "new".getBytes());
        HistoryWriter.awaitAll();
        assertTrue(writer.failed());
        assertEquals("whole", Files.readString(file));

        Files.deleteIfExists(inTheWay);
        writer.save(() -> "new".getBytes());
        HistoryWriter.awaitAll();
        assertFalse(writer.failed());
        assertEquals("new", Files.readString(file));
    }

    @Test void aFailureThatCannotBeLoggedDoesNotStopLaterSaves() throws IOException {
        Path file = write("familytree.dat", "whole");
        HistoryWriter writer = new HistoryWriter(file, true);
        writer.save(() -> {
            throw new IllegalStateException() {
                @Override public String getMessage() {
                    throw new LoggingException("no memory left to log");
                }
            };
        });
        assertTimeoutPreemptively(Duration.ofSeconds(10), HistoryWriter::awaitAll);
        assertTrue(writer.failed());
        writer.save(() -> "new".getBytes());
        assertTimeoutPreemptively(Duration.ofSeconds(10), HistoryWriter::awaitAll);
        assertEquals("new", Files.readString(file));
    }

    @Test void aBrokenFileNeverReplacesTheGoodSaveBesideIt() throws IOException {
        Path file = write("familytree.dat", "cut o");
        Path previous = write("familytree.dat_old", "good");
        HistoryWriter writer = new HistoryWriter(file, false);
        writer.save(() -> "recovered".getBytes());
        HistoryWriter.awaitAll();
        assertEquals("good", Files.readString(previous));
        writer.save(() -> "next".getBytes());
        HistoryWriter.awaitAll();
        assertEquals("recovered", Files.readString(previous));
    }

    @Test void aNewWorldSetsTheOldHistoryAside() throws IOException {
        Path file = world.resolve("familytree.dat");
        Path previous = write("familytree.dat_old", "deleted by an admin");
        HistoryWriter writer = new HistoryWriter(file, true);
        writer.save(() -> "new world".getBytes());
        HistoryWriter.awaitAll();
        assertFalse(Files.exists(previous));
        assertEquals("new world", Files.readString(file));
        assertEquals(2, names(file).size(), "the old history stays under a dated name");
    }

    private Path write(String name, String content) throws IOException {
        return Files.writeString(world.resolve(name), content);
    }

    private static List<String> names(Path file) throws IOException {
        try (Stream<Path> siblings = Files.list(file.getParent())) {
            return siblings.map(path -> path.getFileName().toString()).sorted().toList();
        }
    }
}
