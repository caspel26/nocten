package dev.caspel.nocten.core;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Crash-safe writes and safe backups for every file Nocten keeps. A write goes to a temp file next to the target, is
 * forced to disk, then moved over the target atomically (a plain replacing move where the file system cannot do
 * that). A backup never replaces an earlier one: it is named {@code <file>.bak-<timestamp>}.
 */
public final class AtomicFiles {
    private AtomicFiles() {}

    @FunctionalInterface
    public interface Writer { void write(OutputStream out) throws IOException; }

    public static void write(Path file, String prefix, Writer writer) throws IOException {
        Path target = file.toAbsolutePath();
        Files.createDirectories(target.getParent());
        Path temp = Files.createTempFile(target.getParent(), prefix, ".tmp");
        try {
            try (OutputStream out = Files.newOutputStream(temp)) { writer.write(out); }
            try (FileChannel ch = FileChannel.open(temp, StandardOpenOption.WRITE)) { ch.force(true); }
            try {
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (java.nio.file.FileSystemException atomicFailed) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static Path freeBackupName(Path file) {
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS"));
        Path bak = file.resolveSibling(file.getFileName() + ".bak-" + stamp);
        for (int n = 2; Files.exists(bak); n++) bak = file.resolveSibling(file.getFileName() + ".bak-" + stamp + "-" + n);
        return bak;
    }

    /** Copies {@code file} to a new timestamped backup and leaves the original. Returns the backup, or null on failure. */
    public static Path backupCopy(Path file) {
        try {
            Path bak = freeBackupName(file);
            Files.copy(file, bak);
            return bak;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** Moves {@code file} aside to a new timestamped backup. Returns the backup, or null on failure (file untouched). */
    public static Path moveAside(Path file) {
        try {
            Path bak = freeBackupName(file);
            Files.move(file, bak);
            return bak;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }
}
