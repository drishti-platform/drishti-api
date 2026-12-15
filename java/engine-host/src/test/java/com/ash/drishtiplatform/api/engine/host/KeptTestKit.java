/*
 * Drishti Engine · engines by contract, proven with a JDK only.
 *
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>.
 * All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL.
 *
 * This file is the confidential and proprietary property of Ashutosh Sinha.
 * Unauthorised copying, use, modification, distribution or disclosure of this
 * file, via any medium, is strictly prohibited except with the express prior
 * written permission of the copyright holder.
 *
 * See the LICENSE file in the root of this repository for the full terms.
 */
package com.ash.drishtiplatform.api.engine.host;

import com.ash.drishtiplatform.api.engine.Answer;
import com.ash.drishtiplatform.api.engine.Control;
import com.ash.drishtiplatform.api.engine.Request;
import com.ash.drishtiplatform.api.engine.Session;
import com.ash.drishtiplatform.api.engine.Snapshot;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/** Shared fixtures of the kept-image tests: sessions the host keys by identity, small images of a known size, and counts of files on disk. */
final class KeptTestKit {

    private KeptTestKit() {
    }

    /** A session object the host keys by identity. */
    static Session session() {
        return new Session() {
            @Override public Snapshot snapshot() { return null; }
            @Override public Answer ask(Request request, Control control) { return null; }
            @Override public long memoryBytes() { return 0; }
            @Override public void close() { }
        };
    }

    /** What a session is keyed by: its snapshot, its input stamp and its visibility. */
    record Of(String snapshot, String stamp, String visibility) {}

    static KeptImages.Keyed keyed(Of of) {
        return new KeptImages.Keyed(of.snapshot(), new TreeMap<>(Map.of("rows", of.stamp())), of.visibility());
    }

    /** The old public constructor: no queue, a byte limit (what the existing tests use). */
    static KeptImages images(Path root, Map<Session, Of> keys, long limitBytes) {
        return new KeptImages(root, "e", "1.0.0", "d", "o", s -> keys.containsKey(s) ? keyed(keys.get(s)) : null, KeptImages.Mapper.JDK, limitBytes);
    }

    static Map<Session, Of> keys() {
        return new ConcurrentHashMap<>();
    }

    /** An image of one float part of {@code rows} rows (about {@code rows * 16} bytes). */
    static com.ash.drishtiplatform.api.engine.Kept.ImageBuilder rows(int rows) {
        return w -> w.floats("rows", rows, 4, (r, into) -> {
            for (int i = 0; i < 4; i++) {
                into[i] = r + i;
            }
        });
    }

    /** The {@code .kept} files under {@code root}. */
    static java.util.List<Path> kept(Path root) throws java.io.IOException {
        try (Stream<Path> s = Files.walk(root)) {
            return s.filter(p -> p.toString().endsWith(".kept")).sorted().toList();
        }
    }

    static long size(Path file) throws java.io.IOException {
        return Files.size(file);
    }

    /** A clock the test moves. */
    static final class Moving extends java.time.Clock {
        private volatile long now;

        Moving(long start) {
            this.now = start;
        }

        void advance(java.time.Duration d) {
            now += d.toMillis();
        }

        @Override public java.time.ZoneId getZone() { return java.time.ZoneOffset.UTC; }
        @Override public java.time.Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public java.time.Instant instant() { return java.time.Instant.ofEpochMilli(now); }
        @Override public long millis() { return now; }
    }

    static final Map<String, Object> INSTANCE = KeptImages.instance("e", "1.0.0", "d", "o");

    /** An image file the way the host writes it: {@code <dir>/<name>-<32 hex>.kept}, its header naming {@code instance} and {@code visibility}. */
    static Path image(Path dir, String name, Map<String, Object> instance, String visibility, int rows, long mtime) throws Exception {
        String hex = String.format("%032x", (name + dir.getFileName() + visibility + rows + instance).hashCode() & 0xffffffffL);
        Path f = dir.resolve(name + "-" + hex + ".kept");
        Map<String, Object> h = new java.util.LinkedHashMap<>(instance);
        h.put("digest", hex);
        h.put("name", name);
        if (visibility != null) {
            h.put("visibility", visibility);
        }
        ImageFile.write(f, h, rows(rows));
        Files.setLastModifiedTime(f, java.nio.file.attribute.FileTime.fromMillis(mtime));
        return f;
    }
}
