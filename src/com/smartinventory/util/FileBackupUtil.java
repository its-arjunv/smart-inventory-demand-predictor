package com.smartinventory.util;

import com.smartinventory.exception.StorageException;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Byte-stream based backup utility using FileInputStream and FileOutputStream.
 * Copies raw bytes of data files into a timestamped backup folder without modifying encoding.
 */
public final class FileBackupUtil {

    private static final DateTimeFormatter BACKUP_TS_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");
    private static final int BUFFER_SIZE = 4096;

    private FileBackupUtil() {
        // Utility class
    }

    /**
     * Copies a single file byte-by-byte (using a 4 KB buffer) via FileInputStream and FileOutputStream.
     */
    public static void copyFileBytes(Path source, Path destination) {
        try {
            if (destination.getParent() != null) {
                Files.createDirectories(destination.getParent());
            }
            File srcFile = source.toFile();
            File dstFile = destination.toFile();
            try (FileInputStream fis = new FileInputStream(srcFile);
                 FileOutputStream fos = new FileOutputStream(dstFile)) {
                byte[] buffer = new byte[BUFFER_SIZE];
                int bytesRead;
                while ((bytesRead = fis.read(buffer)) != -1) {
                    fos.write(buffer, 0, bytesRead);
                }
                fos.flush();
            }
        } catch (IOException e) {
            throw new StorageException("Failed to back up file from " + source + " to " + destination, e);
        }
    }

    /**
     * Creates a timestamped backup directory under backupRoot and copies all existing source files.
     *
     * @return list of backed-up destination paths
     */
    public static List<Path> backupFiles(Path backupRoot, List<Path> sourceFiles) {
        String timestamp = LocalDateTime.now().format(BACKUP_TS_FORMAT);
        Path targetDir = backupRoot.resolve("backup_" + timestamp);
        List<Path> createdBackups = new ArrayList<>();

        try {
            Files.createDirectories(targetDir);
        } catch (IOException e) {
            throw new StorageException("Could not create backup directory: " + targetDir, e);
        }

        for (Path source : sourceFiles) {
            if (source != null && Files.exists(source)) {
                Path dest = targetDir.resolve(source.getFileName());
                copyFileBytes(source, dest);
                createdBackups.add(dest);
            }
        }
        return createdBackups;
    }
}
