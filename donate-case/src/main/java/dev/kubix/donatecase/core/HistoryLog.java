package dev.kubix.donatecase.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;

/** Append-only open history ({@code history.log}) with tail reads and size trimming. */
public final class HistoryLog {
    private final Path file;

    public HistoryLog(Path file) {
        this.file = file;
    }

    public Path file() {
        return file;
    }

    public synchronized void append(String line) throws IOException {
        if (file.getParent() != null) Files.createDirectories(file.getParent());
        Files.writeString(file, line + System.lineSeparator(), StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    /** Last {@code n} lines, oldest first. */
    public synchronized List<String> tail(int n) throws IOException {
        if (!Files.exists(file)) return List.of();
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        if (lines.size() <= n) return lines;
        return new ArrayList<>(lines.subList(lines.size() - n, lines.size()));
    }

    /** Keeps only the last {@code maxLines} lines when the file grows past them. */
    public synchronized void trim(int maxLines) throws IOException {
        if (maxLines < 1 || !Files.exists(file)) return;
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        if (lines.size() <= maxLines) return;
        Files.write(file, lines.subList(lines.size() - maxLines, lines.size()),
                StandardCharsets.UTF_8, StandardOpenOption.TRUNCATE_EXISTING);
    }
}
