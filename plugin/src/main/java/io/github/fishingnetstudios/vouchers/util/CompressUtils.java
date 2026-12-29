package io.github.fishingnetstudios.vouchers.util;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

public final class CompressUtils {
    public static void compressAndWriteString(String content, File file) throws IOException {
        Path target = file.toPath().toAbsolutePath();
        Path temp = Files.createTempFile(target.getParent(), file.getName(), ".tmp");
        try {
            try (var out = new GZIPOutputStream(Files.newOutputStream(temp))) {
                out.write(content.getBytes(StandardCharsets.UTF_8));
            }
            try {
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    public static String readAndDecompressString(File file) throws IOException {
        try (var stream = Files.newInputStream(file.toPath()); var in = new GZIPInputStream(stream)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
