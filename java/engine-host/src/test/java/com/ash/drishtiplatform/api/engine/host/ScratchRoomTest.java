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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ash.drishtiplatform.api.engine.Answer;
import com.ash.drishtiplatform.api.engine.Control;
import com.ash.drishtiplatform.api.engine.EngineException;
import com.ash.drishtiplatform.api.engine.Request;
import com.ash.drishtiplatform.api.engine.Scratch;
import com.ash.drishtiplatform.api.engine.Session;
import com.ash.drishtiplatform.api.engine.Snapshot;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The host's guard of the disk (ENG-5003) as scratch rows grow: refused in words, the build's files gone, the host usable after. */
class ScratchRoomTest {

    static final int W = 509;

    private static void grow(Scratch s, long bytes) throws EngineException {
        double[] row = new double[W];
        for (long b = 0; b < bytes; b += 8L * W) {
            s.add(row, W);
        }
    }

    private static long leftOver(Path dir) throws Exception {
        try (Stream<Path> s = Files.walk(dir)) {
            return s.filter(p -> p.getFileName().toString().endsWith(".part")).count();
        }
    }

    @Test
    void aRoomThatRefusesAtSixtyFourMegabytesStopsTheBuildAndLeavesNothing(@TempDir Path dir) throws Exception {
        KeptImages.Room room = (d, written) -> {
            if (written >= 64L << 20) {
                throw KeptImages.refused(d, written, 5L << 30, "drishti.disk.min-free-gb");
            }
        };
        Path f = dir.resolve("a/x.kept");
        assertThatThrownBy(() -> ImageFile.write(f, Map.of("digest", "d"), w -> grow(w.scratch("rows", W), 200L << 20), true,
                KeptImages.Mapper.JDK, room, new AtomicLong())).isInstanceOf(EngineException.class)
                .hasMessageContaining("the kept images' disk cannot hold this build").hasMessageContaining("drishti.disk.min-free-gb")
                .extracting(e -> ((EngineException) e).code()).isEqualTo("ENG-5003");
        assertThat(leftOver(dir)).isZero();
        assertThat(f).doesNotExist();
    }

    @Test
    void theKeptImagesAskTheirRoomAndTheNextBuildWithRoomSeals(@TempDir Path dir) throws Exception {
        KeptImages kept = new KeptImages(dir, "eng", "1", "dh", "oh", s -> new KeptImages.Keyed("snap", new TreeMap<>(), "all"),
                KeptImages.Mapper.JDK, 0);
        Session session = new Session() {
            @Override public Snapshot snapshot() { return null; }
            @Override public Answer ask(Request request, Control control) { return null; }
            @Override public long memoryBytes() { return 0; }
            @Override public void close() { }
        };
        boolean[] full = {true};
        kept.room((d, written) -> {
            if (full[0]) {
                throw KeptImages.refused(d, written, 0, "test");
            }
        });
        assertThatThrownBy(() -> kept.build(session, "book", w -> grow(w.scratch("rows", W), 100L << 20))).isInstanceOf(EngineException.class)
                .extracting(e -> ((EngineException) e).code()).isEqualTo("ENG-5003");
        assertThat(leftOver(dir)).isZero();
        full[0] = false;
        kept.build(session, "book", w -> grow(w.scratch("rows", W), 100L << 20));
        assertThat(kept.find(session, "book")).isPresent();
        assertThat(leftOver(dir)).isZero();
        assertThat(((Number) kept.describe().get("scratchBytes")).longValue()).isZero();
    }
}
