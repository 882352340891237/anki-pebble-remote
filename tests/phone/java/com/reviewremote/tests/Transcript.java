package com.reviewremote.tests;

import static org.junit.Assert.fail;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Writes down what the app did, step by step, and compares it with a file in expected/.
 *
 * The app works on several threads, so within a step only the order inside one channel (the voice, the watch's
 * card, AnkiDroid...) is certain. The channels are written one after the other.
 */
final class Transcript {
    private final StringBuilder text = new StringBuilder();
    private final Map<String, List<String>> step = new TreeMap<>();
    private final Map<String, String> latest = new TreeMap<>();
    private final Map<String, String> written = new TreeMap<>();
    private long lastChange = System.nanoTime();

    synchronized void add(String channel, String what) {
        step.computeIfAbsent(channel, c -> new ArrayList<>()).add(what);
        lastChange = System.nanoTime();
    }

    /** For what may be sent more often than needed: only the last of a step is written, and only if it is new. */
    synchronized void state(String channel, String now) {
        latest.put(channel, now);
        lastChange = System.nanoTime();
    }

    /** The same, when another line of this step says it already. */
    synchronized void known(String channel, String now) {
        latest.put(channel, now);
        written.put(channel, now);
    }

    /** Milliseconds of real time since anything happened. */
    synchronized long quietFor() {
        return (System.nanoTime() - lastChange) / 1_000_000;
    }

    synchronized void begin(String title) {
        end();
        text.append("\n> ").append(title).append('\n');
        lastChange = System.nanoTime();
    }

    private void end() {
        step.forEach((channel, lines) -> {
            for (String line : lines) text.append("  ").append(channel).append(": ").append(line).append('\n');
        });
        step.clear();
        latest.forEach((channel, now) -> {
            if (!now.equals(written.put(channel, now))) text.append("  ").append(channel).append(": ").append(now).append('\n');
        });
    }

    synchronized void compareWith(String file) {
        end();
        compare(file, text.toString().trim() + "\n");
    }

    /** Fails if the text differs from expected/file. With ACCEPT=1 in the environment the file is written anew. */
    static void compare(String file, String actual) {
        Path expected = Paths.get(System.getProperty("expected"), file);
        if (System.getenv("ACCEPT") != null) {
            write(System.getProperty("expected"), file, actual);
        } else if (!read(expected).equals(actual)) {
            Path got = write(System.getProperty("actual"), file, actual);
            fail("not as expected, see: diff " + expected.normalize() + " " + got.normalize());
        }
    }

    private static String read(Path path) {
        try {
            return Files.exists(path) ? new String(Files.readAllBytes(path), StandardCharsets.UTF_8) : "";
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static Path write(String folder, String file, String text) {
        Path path = Paths.get(folder, file);
        try {
            Files.createDirectories(path.getParent());
            return Files.write(path, text.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
