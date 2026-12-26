package com.egakh.familytree.data;

import com.egakh.familytree.FamilyTreeMod;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

/**
 * Writes the history file on a background thread. The new bytes replace the old file in one step, so a crash or a
 * full disk leaves one whole save, and the save before it stays beside it as {@code familytree.dat_old}.
 */
public final class HistoryWriter {
    public interface Content {
        byte[] encode() throws Exception;
    }

    private static final int MOVE_ATTEMPTS = 5;
    private static final long MOVE_RETRY_MILLIS = 100;
    private static final Set<HistoryWriter> BUSY = new HashSet<>();

    private final Path file;
    private boolean fileIsWhole;
    private Content waiting;
    private volatile boolean failed;

    /** {@code fileIsWhole} is false when the file on disk is broken, so it never replaces the good save beside it. */
    public HistoryWriter(Path file, boolean fileIsWhole) {
        this.file = file;
        this.fileIsWhole = fileIsWhole;
    }

    public static Path previous(Path file) {
        return file.resolveSibling(file.getFileName() + "_old");
    }

    /** Encodes and writes on the background thread. A newer save replaces one that is still waiting for its turn. */
    public void save(Content content) {
        synchronized (BUSY) {
            waiting = content;
            if (!BUSY.add(this)) return;
        }
        try {
            Thread thread = new Thread(this::writeWaiting, "Family Tree save");
            thread.setDaemon(false);
            thread.start();
        } catch (OutOfMemoryError noThread) {
            writeWaiting();
        }
    }

    /** True after a write failed, until a later one succeeds. The history on disk is then older than the game's. */
    public boolean failed() {
        return failed;
    }

    /** Returns once every save handed to a writer so far is on disk or has failed. */
    public static void awaitAll() {
        boolean interrupted = false;
        synchronized (BUSY) {
            while (!BUSY.isEmpty()) {
                try {
                    BUSY.wait();
                } catch (InterruptedException stopWaiting) {
                    interrupted = true;
                }
            }
        }
        if (interrupted) Thread.currentThread().interrupt();
    }

    private void writeWaiting() {
        while (true) {
            Content next;
            synchronized (BUSY) {
                next = waiting;
                waiting = null;
                if (next == null) {
                    BUSY.remove(this);
                    BUSY.notifyAll();
                    return;
                }
            }
            try {
                write(next.encode());
                failed = false;
            } catch (Throwable failure) {
                failed = true;
                report(failure);
            }
        }
    }

    /** Out of memory, logging can fail as well. The thread must live on, or later saves and a server stop wait forever. */
    private void report(Throwable failure) {
        try {
            FamilyTreeMod.LOGGER.error("Could not save Family Tree history to {}. The last save there is unchanged. "
                    + "While the server runs, the next save tries again.", file, failure);
        } catch (Throwable cannotLog) {
            return;
        }
    }

    private void write(byte[] bytes) throws IOException {
        Files.createDirectories(file.getParent());
        Path temporary = writeTemporary(file, bytes);
        try {
            if (Files.notExists(file)) setPreviousAside();
            else if (fileIsWhole) copy(file, previous(file));
        } catch (IOException failure) {
            FamilyTreeMod.LOGGER.warn("Could not keep the previous Family Tree save beside {}", file, failure);
        }
        replace(temporary, file);
        fileIsWhole = true;
    }

    /** Without a history file the world starts over, so an older history must not come back from the save beside it. */
    private void setPreviousAside() throws IOException {
        Path previous = previous(file);
        if (Files.exists(previous))
            Files.move(previous, previous.resolveSibling(previous.getFileName() + "-" + BackupFiles.timestamp(LocalDateTime.now())));
    }

    /** Copies so that {@code target} is never cut off. A hard link would share its bytes with a mod that writes in place. */
    public static void copy(Path source, Path target) throws IOException {
        Path temporary = writeTemporary(target, Files.readAllBytes(source));
        Files.setLastModifiedTime(temporary, Files.getLastModifiedTime(source));
        replace(temporary, target);
    }

    private static Path writeTemporary(Path target, byte[] bytes) throws IOException {
        Path temporary = target.resolveSibling(target.getFileName() + ".tmp");
        try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING,
                StandardOpenOption.WRITE)) {
            ByteBuffer buffer = ByteBuffer.wrap(bytes);
            while (buffer.hasRemaining()) channel.write(buffer);
            channel.force(true);
        } catch (IOException failure) {
            Files.deleteIfExists(temporary);
            throw failure;
        }
        return temporary;
    }

    private static void replace(Path temporary, Path target) throws IOException {
        for (int attempt = 1; ; attempt++) {
            try {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                break;
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
                break;
            } catch (FileSystemException heldOpen) {
                // Windows refuses while a virus scanner or a backup tool has the file open.
                if (attempt == MOVE_ATTEMPTS) throw heldOpen;
                pause();
            }
        }
        try (FileChannel folder = FileChannel.open(target.toAbsolutePath().getParent(), StandardOpenOption.READ)) {
            folder.force(true);
        } catch (IOException unsupportedOnWindows) {
            return;
        }
    }

    private static void pause() {
        try {
            Thread.sleep(MOVE_RETRY_MILLIS);
        } catch (InterruptedException retryNow) {
            Thread.currentThread().interrupt();
        }
    }
}
