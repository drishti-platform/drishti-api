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

import com.ash.drishtiplatform.api.engine.EngineException;
import com.ash.drishtiplatform.api.engine.Image;
import com.ash.drishtiplatform.api.engine.RequestClass;
import com.ash.drishtiplatform.api.engine.Session;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Builds through {@link KeptImages} with a queue: one build per key, bounded followers, a failed builder retried, no queue = today's behaviour. */
class KeptImagesQueueTest {

    private static KeptImages images(Path root, Map<Session, KeptTestKit.Of> keys, BuildQueue q, Supplier<BuildQueue.Waiter> w) {
        KeptDisk disk = new KeptDisk(root, KeptTestKit.INSTANCE, new KeptDisk.Settings(0, 0, Duration.ofMinutes(10)), Clock.systemUTC(), true);
        return new KeptImages(disk, "e", "1.0.0", "d", "o", s -> KeptTestKit.keyed(keys.get(s)), KeptImages.Mapper.JDK, q, w, () -> new Budget(1L << 40));
    }

    private static void nap(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException x) {
            Thread.currentThread().interrupt();
        }
    }

    private static BuildQueue queue(int limit) {
        return new BuildQueue(new BuildQueue.Settings(4, 0, limit, Duration.ofSeconds(30)), () -> 24, Clock.systemUTC(), null);
    }

    private static BuildQueue.Waiter batch() {
        return new BuildQueue.Waiter("e", RequestClass.BATCH, null, s -> { }, "date=2026-09-30");
    }

    @Test
    void twoDifferentKeysBuildOneAfterTheOtherAtLimitOne(@TempDir Path root) throws Exception {
        Map<Session, KeptTestKit.Of> keys = KeptTestKit.keys();
        Session s = KeptTestKit.session();
        keys.put(s, new KeptTestKit.Of("date=2026-09-30", "v1", "all"));
        KeptImages k = images(root, keys, queue(1), () -> batch());
        AtomicInteger now = new AtomicInteger();
        AtomicInteger most = new AtomicInteger();
        ExecutorService ex = Executors.newFixedThreadPool(2);
        List<Future<Image>> fs = new ArrayList<>();
        for (String n : List.of("a", "b")) {
            fs.add(ex.submit(() -> k.build(s, n, w -> {
                most.accumulateAndGet(now.incrementAndGet(), Math::max);
                nap(150);
                now.decrementAndGet();
                KeptTestKit.rows(10).write(w);
            })));
        }
        for (Future<Image> f : fs) {
            f.get(10, TimeUnit.SECONDS);
        }
        ex.shutdown();
        assertThat(most.get()).isEqualTo(1);
        k.close();
    }

    @Test
    void theSameKeyFromSixteenThreadsWritesOnceAndLeasesSixteenTimes(@TempDir Path root) throws Exception {
        Map<Session, KeptTestKit.Of> keys = KeptTestKit.keys();
        Session s = KeptTestKit.session();
        keys.put(s, new KeptTestKit.Of("date=2026-09-30", "v1", "all"));
        KeptImages k = images(root, keys, queue(2), () -> batch());
        AtomicInteger writes = new AtomicInteger();
        ExecutorService ex = Executors.newFixedThreadPool(16);
        List<Future<Image>> fs = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            fs.add(ex.submit(() -> k.build(s, "book", w -> {
                writes.incrementAndGet();
                nap(50);
                KeptTestKit.rows(10).write(w);
            })));
        }
        for (Future<Image> f : fs) {
            assertThat(f.get(10, TimeUnit.SECONDS)).isNotNull();
        }
        ex.shutdown();
        assertThat(writes.get()).isEqualTo(1);
        assertThat(k.list()).singleElement().satisfies(l -> assertThat(l.leases()).isEqualTo(1));          // one session, leased 16 times
        k.close();
    }

    @Test
    void anInteractiveFollowerIsToldENG5025WhileTheBuilderSleepsThenFindsTheImage(@TempDir Path root) throws Exception {
        Map<Session, KeptTestKit.Of> keys = KeptTestKit.keys();
        Session s = KeptTestKit.session();
        Session t = KeptTestKit.session();
        keys.put(s, new KeptTestKit.Of("date=2026-09-30", "v1", "all"));
        keys.put(t, new KeptTestKit.Of("date=2026-09-30", "v1", "all"));
        ThreadLocal<BuildQueue.Waiter> who = ThreadLocal.withInitial(KeptImagesQueueTest::batch);
        KeptImages k = images(root, keys, queue(2), who::get);
        ExecutorService ex = Executors.newFixedThreadPool(1);
        Future<Image> builder = ex.submit(() -> k.build(s, "book", w -> {
            nap(1000);
            KeptTestKit.rows(10).write(w);
        }));
        Thread.sleep(200);
        who.set(new BuildQueue.Waiter("e", RequestClass.INTERACTIVE, Duration.ofMillis(100), x -> { }, "date=2026-09-30"));
        try {
            k.build(t, "book", w -> { throw new AssertionError("a follower never builds"); });
            throw new AssertionError("expected ENG-5025");
        } catch (EngineException x) {
            assertThat(x.code()).isEqualTo("ENG-5025");
            assertThat(x.detail().get("stage")).startsWith("book is being built since ");
        } finally {
            who.remove();
        }
        builder.get(10, TimeUnit.SECONDS);
        assertThat(k.build(t, "book", w -> { throw new AssertionError("found, not built"); })).isNotNull();
        ex.shutdown();
        k.close();
    }

    @Test
    void aBuilderThatThrowsLetsAFollowerTryAndBuild(@TempDir Path root) throws Exception {
        Map<Session, KeptTestKit.Of> keys = KeptTestKit.keys();
        Session s = KeptTestKit.session();
        keys.put(s, new KeptTestKit.Of("date=2026-09-30", "v1", "all"));
        KeptImages k = images(root, keys, queue(2), () -> batch());
        AtomicInteger tries = new AtomicInteger();
        ExecutorService ex = Executors.newFixedThreadPool(2);
        Future<Object> bad = ex.submit(() -> {
            try {
                k.build(s, "book", w -> {
                    tries.incrementAndGet();
                    try {
                        Thread.sleep(200);
                    } catch (InterruptedException x) {
                        Thread.currentThread().interrupt();
                    }
                    throw new EngineException("ENG-9000", EngineException.Kind.FAILED, "the first builder fails");
                });
                return "built";
            } catch (EngineException x) {
                return x.code();
            }
        });
        Thread.sleep(80);
        Future<Image> follower = ex.submit(() -> k.build(s, "book", w -> {
            tries.incrementAndGet();
            KeptTestKit.rows(10).write(w);
        }));
        assertThat(bad.get(10, TimeUnit.SECONDS)).isEqualTo("ENG-9000");
        assertThat(follower.get(10, TimeUnit.SECONDS)).isNotNull();
        assertThat(tries.get()).isEqualTo(2);
        ex.shutdown();
        k.close();
    }

    @Test
    void aNullQueueIsTodaysBehaviour(@TempDir Path root) throws Exception {
        Map<Session, KeptTestKit.Of> keys = KeptTestKit.keys();
        Session s = KeptTestKit.session();
        keys.put(s, new KeptTestKit.Of("date=2026-09-30", "v1", "all"));
        KeptImages k = KeptTestKit.images(root, keys, 0);
        assertThat(k.build(s, "book", KeptTestKit.rows(10))).isNotNull();
        assertThat(k.find(s, "book")).isPresent();
        k.close();
    }

    @Test
    void describeShowsMappedLeasedAndDiskBytes(@TempDir Path root) throws Exception {
        Map<Session, KeptTestKit.Of> keys = KeptTestKit.keys();
        Session s = KeptTestKit.session();
        keys.put(s, new KeptTestKit.Of("date=2026-09-30", "v1", "all"));
        KeptImages k = KeptTestKit.images(root, keys, 1);                       // a cap of one byte
        k.build(s, "book", KeptTestKit.rows(50));
        Map<String, Object> d = k.describe();
        assertThat(d).containsEntry("images", 1);
        assertThat((Long) d.get("leasedBytes")).isPositive();
        @SuppressWarnings("unchecked") Map<String, Object> disk = (Map<String, Object>) d.get("disk");
        assertThat((Long) disk.get("diskBytes")).as("leased: over the cap, kept").isGreaterThan((Long) disk.get("limitBytes"));
        k.release(s);
        assertThat(KeptTestKit.kept(root)).as("unleased and over the cap: gone").isEmpty();
        k.close();
    }
}
