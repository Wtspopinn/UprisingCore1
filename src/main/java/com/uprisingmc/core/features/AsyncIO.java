package com.uprisingmc.core.features;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

/**
 * Single-threaded, ordered, crash-safe file writer used by all gameplay systems.
 * <p>Callers serialise their data to a String on the main thread, then hand it here. Writes go to a
 * temporary file first and are then atomically moved over the target, so a crash never leaves a
 * half-written data file. Because one thread performs every write in submission order, a stale
 * snapshot can never overwrite a newer one.</p>
 */
public final class AsyncIO {
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "UprisingCore-IO");
        t.setDaemon(false);
        return t;
    });
    private final Logger log;

    public AsyncIO(Logger log) { this.log = log; }

    /** Queue a write. Safe to call from the main thread. */
    public void write(File target, String content) {
        executor.execute(() -> writeNow(target, content));
    }

    /** Write immediately on the calling thread (used during shutdown). Waits for queued writes first via {@link #shutdown()}. */
    public void writeNow(File target, String content) {
        try {
            File parent = target.getParentFile();
            if (parent != null) parent.mkdirs();
            File tmp = new File(target.getPath() + ".tmp");
            Files.writeString(tmp.toPath(), content, StandardCharsets.UTF_8);
            try {
                Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicFail) {
                Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            log.severe("Could not save " + target.getName() + ": " + e.getMessage());
        }
    }

    public void delete(File target) {
        executor.execute(() -> { //noinspection ResultOfMethodCallIgnored
            target.delete(); });
    }

    /** Finish all queued writes. Call from onDisable after the last write was queued. */
    public void shutdown() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(30, TimeUnit.SECONDS)) log.warning("Timed out waiting for data writes to finish.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
