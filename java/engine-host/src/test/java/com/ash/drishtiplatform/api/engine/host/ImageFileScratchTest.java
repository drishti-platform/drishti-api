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
import com.ash.drishtiplatform.api.engine.DoubleVectors;
import com.ash.drishtiplatform.api.engine.EngineException;
import com.ash.drishtiplatform.api.engine.Request;
import com.ash.drishtiplatform.api.engine.Scratch;
import com.ash.drishtiplatform.api.engine.Session;
import com.ash.drishtiplatform.api.engine.Snapshot;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Scratch rows of an image build: the host owns them, counts them while they live, and leaves nothing but the sealed image. */
class ImageFileScratchTest {

    private static List<String> files(Path dir) throws Exception {
        try (Stream<Path> s = Files.list(dir)) {
            return s.map(p -> p.getFileName().toString()).sorted().toList();
        }
    }

    @Test
    void aBuilderThatMakesTwoScratchesAndThrowsLeavesNoFile(@TempDir Path dir) throws Exception {
        Path f = dir.resolve("a-x.kept");
        AtomicLong live = new AtomicLong();
        assertThatThrownBy(() -> ImageFile.write(f, Map.of("digest", "d"), w -> {
            Scratch a = w.scratch("a", 4);
            Scratch b = w.scratch("b", 4);
            a.add(new double[] {1, 2, 3, 4}, 4);
            b.add(new double[] {5, 6, 7, 8}, 4);
            try {
                assertThat(files(dir)).contains("a-x.kept.0.rows.part", "a-x.kept.1.rows.part", "a-x.kept.part");
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            throw new EngineException("ENG-3006", EngineException.Kind.REFUSED, "refused", Map.of(), null);
        }, true, KeptImages.Mapper.JDK, KeptImages.Room.FREE_SPACE, live)).isInstanceOf(EngineException.class);
        assertThat(files(dir)).isEmpty();
        assertThat(live.get()).isZero();
    }

    @Test
    void aBuilderThatSucceedsLeavesOnlyTheImageAndTheRowsWereReadWhileItBuilt(@TempDir Path dir) throws Exception {
        Path f = dir.resolve("a-x.kept");
        AtomicLong live = new AtomicLong();
        double[] sum = new double[1];
        ImageFile.write(f, Map.of("digest", "d"), w -> {
            Scratch s = w.scratch("rows", 3);
            for (int i = 0; i < 100; i++) {
                s.add(new double[] {i, 2 * i, 3 * i}, 3);
            }
            DoubleVectors v = s.finish();
            w.doubles("copy", 100, 3, (i, into) -> v.row(99 - i).get(0, into, 0, 3));   // read back in another order, written as a part
            sum[0] = v.value(10, 2);
            assertThat(live.get()).isEqualTo(8L * 100 * 3);
        }, true, KeptImages.Mapper.JDK, KeptImages.Room.FREE_SPACE, live);
        assertThat(sum[0]).isEqualTo(30);
        assertThat(files(dir)).containsExactly("a-x.kept");
        assertThat(live.get()).isZero();
        ImageFile.Mapped m = ImageFile.open(f, KeptImages.Mapper.JDK, h -> true);
        assertThat(m.doubles("copy", null, com.ash.drishtiplatform.api.engine.Lease.FOREVER).value(0, 1)).isEqualTo(198);
        m.release();
    }

    @Test
    void theKeptImagesCountScratchBytesWhileABuildRunsAndZeroAfter(@TempDir Path dir) throws Exception {
        KeptImages kept = new KeptImages(dir, "eng", "1", "dh", "oh", s -> new KeptImages.Keyed("snap", new java.util.TreeMap<>(), "all"),
                KeptImages.Mapper.JDK, 0);
        Session session = new Session() {
            @Override public Snapshot snapshot() { return null; }
            @Override public Answer ask(Request request, Control control) { return null; }
            @Override public long memoryBytes() { return 0; }
            @Override public void close() { }
        };
        CountDownLatch in = new CountDownLatch(1);
        CountDownLatch go = new CountDownLatch(1);
        long[] during = {-1};
        Thread t = new Thread(() -> {
            try {
                kept.build(session, "book", w -> {
                    Scratch s = w.scratch("rows", 8);
                    s.add(new double[8], 8);
                    s.add(new double[8], 8);
                    s.finish();
                    in.countDown();
                    try {
                        go.await();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    w.doubles("p", 1, 1, (i, into) -> into[0] = 1);
                });
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        t.start();
        in.await();
        during[0] = ((Number) kept.describe().get("scratchBytes")).longValue();
        go.countDown();
        t.join();
        assertThat(during[0]).isEqualTo(8L * 2 * 8);
        assertThat(((Number) kept.describe().get("scratchBytes")).longValue()).isZero();
    }
}
