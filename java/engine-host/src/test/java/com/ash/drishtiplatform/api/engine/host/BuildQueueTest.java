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

import com.ash.drishtiplatform.api.engine.EngineException;
import com.ash.drishtiplatform.api.engine.MemoryBudget;
import com.ash.drishtiplatform.api.engine.RequestClass;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.IntSupplier;
import org.junit.jupiter.api.Test;

/** The host's build queue: the limit, FIFO with one bounded skip, nested builds, interactive bounds and holds, learning, the force warning. */
class BuildQueueTest {

    private static BuildQueue queue(int cores, int cpb, int max, int force) {
        return new BuildQueue(new BuildQueue.Settings(cpb, max, force, Duration.ofSeconds(30), "drishti.engine-lib.builds"), (IntSupplier) () -> cores, Clock.systemUTC(), null);
    }

    private static BuildQueue.Waiter batch(String engine) {
        return new BuildQueue.Waiter(engine, RequestClass.BATCH, null, s -> { }, "date=2026-09-30").withName("book");
    }

    private static void waitFor(java.util.function.BooleanSupplier c) throws Exception {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!c.getAsBoolean()) {
            if (System.nanoTime() > end) {
                throw new AssertionError("timed out");
            }
            Thread.sleep(5);
        }
    }

    /** A build running on a thread of its own until closed (a ticket belongs to the thread that took it). */
    private static AutoCloseable hold(BuildQueue q, String engine, String key, Budget b) throws Exception {
        CountDownLatch in = new CountDownLatch(1);
        CountDownLatch out = new CountDownLatch(1);
        Thread t = new Thread(() -> {
            try (BuildQueue.Ticket k = q.enter(key, b, batch(engine))) {
                in.countDown();
                out.await();
            } catch (Exception x) {
                throw new IllegalStateException(x);
            }
        });
        t.start();
        in.await();
        return () -> {
            out.countDown();
            t.join();
        };
    }

    @SuppressWarnings("unchecked")
    private static int waiting(BuildQueue q) {
        return ((List<Object>) q.describe().get("waiting")).size();
    }

    @Test
    void theLimitIsForceElseCoresOverCoresPerBuildBoundedByMaxAndAtLeastOne() {
        assertThat(queue(24, 4, 0, 0).describe()).containsEntry("limit", 6).containsEntry("by", "cores");
        assertThat(queue(24, 4, 3, 0).describe()).containsEntry("limit", 3).containsEntry("by", "cap");
        assertThat(queue(24, 4, 3, 5).describe()).containsEntry("limit", 5).containsEntry("by", "force");
        assertThat(queue(2, 4, 0, 0).describe()).containsEntry("limit", 1);
    }

    @Test
    void describeHasExactlyTheDocumentedKeys() {
        assertThat(queue(8, 4, 0, 0).describe().keySet()).containsExactly("limit", "by", "computed", "force", "running", "waiting", "memoryFit", "counts",
                "waitMillis", "buildMillis", "warnings");
    }

    @Test
    void waitersAreAdmittedInTheOrderTheyEntered() throws Exception {
        BuildQueue q = queue(4, 4, 0, 0);                                 // limit 1
        Budget b = new Budget(Long.MAX_VALUE / 4);
        AutoCloseable first = hold(q, "e", "e/0", b);
        List<Integer> order = new CopyOnWriteArrayList<>();
        ExecutorService ex = Executors.newFixedThreadPool(10);
        List<Future<?>> fs = new ArrayList<>();
        for (int i = 1; i <= 10; i++) {
            int n = i;
            fs.add(ex.submit(() -> {
                try (BuildQueue.Ticket t = q.enter("e/" + n, b, batch("e"))) {
                    order.add(n);
                }
                return null;
            }));
            waitFor(() -> waiting(q) == n);
        }
        first.close();
        for (Future<?> f : fs) {
            f.get(10, TimeUnit.SECONDS);
        }
        ex.shutdown();
        assertThat(order).containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9, 10);
    }

    /** A budget whose room is what the test says: a limit and a held reservation. */
    private static Budget room(long limit, long held) throws EngineException {
        Budget b = new Budget(limit);
        if (held > 0) {
            b.reserve(held, "held");
        }
        return b;
    }

    private static void learn(BuildQueue q, String engine, Budget b, long bytes) throws Exception {
        try (BuildQueue.Ticket t = q.enter(engine + "/learn", b, batch(engine))) {
            MemoryBudget.Reservation r = b.reserve(bytes, "build");
            r.close();
        }
    }

    @Test
    void oneBoundedSkipPassesAHeadThatDoesNotFitOnceAndNeverTwice() throws Exception {
        BuildQueue q = queue(8, 4, 0, 0);                                 // limit 2
        long mb = 1 << 20;
        Budget x = new Budget(200 * mb);
        Budget y = new Budget(200 * mb);
        learn(q, "x", x, 100 * mb);
        learn(q, "y", y, 10 * mb);
        MemoryBudget.Reservation taken = x.reserve(150 * mb, "other users");   // 50 MB of room left for x
        AutoCloseable hold = hold(q, "y", "y/hold", y);            // one slot of two taken
        ExecutorService ex = Executors.newFixedThreadPool(3);
        List<String> admitted = new CopyOnWriteArrayList<>();
        Future<?> fx = ex.submit(() -> run(q, "x/head", x, "x", admitted));
        waitFor(() -> waiting(q) == 1);
        Future<?> fy1 = ex.submit(() -> run(q, "y/1", y, "y", admitted));
        waitFor(() -> admitted.contains("y/1"));
        Future<?> fy2 = ex.submit(() -> run(q, "y/2", y, "y", admitted));
        fy1.get(10, TimeUnit.SECONDS);
        assertThat(admitted).as("y1 passed x once").contains("y/1");
        assertThat(((Map<?, ?>) q.describe().get("counts")).get("skips")).isEqualTo(1L);
        hold.close();
        Thread.sleep(300);
        assertThat(admitted).as("y2 is not admitted before x").doesNotContain("y/2", "x/head");
        taken.close();                                                  // room grows: x fits
        waitFor(() -> admitted.contains("x/head"));
        fy2.get(10, TimeUnit.SECONDS);
        fx.get(10, TimeUnit.SECONDS);
        assertThat(admitted).as("x is admitted when it fits, y2 with it").startsWith("y/1").containsExactlyInAnyOrder("y/1", "x/head", "y/2");
        ex.shutdown();
    }

    private static Object run(BuildQueue q, String key, Budget b, String engine, List<String> admitted) {
        try (BuildQueue.Ticket t = q.enter(key, b, batch(engine))) {
            admitted.add(key);
            Thread.sleep(100);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        return null;
    }

    @Test
    void aNestedBuildTakesNoSlotAndKeepsTheOuterOne() throws Exception {
        BuildQueue q = queue(4, 4, 0, 0);
        Budget b = new Budget(Long.MAX_VALUE / 4);
        try (BuildQueue.Ticket outer = q.enter("e/a", b, batch("e"))) {
            BuildQueue.Ticket inner = q.enter("e/b", b, batch("e"));
            assertThat(String.valueOf(q.describe().get("running"))).contains("nested=true");
            inner.close();
            assertThat((List<?>) q.describe().get("running")).hasSize(1);
        }
        assertThat((List<?>) q.describe().get("running")).isEmpty();
    }

    @Test
    void anInteractiveWaiterIsToldENG5025WithTheQueueWordsAndItsPlaceIsHeld() throws Exception {
        BuildQueue q = new BuildQueue(new BuildQueue.Settings(4, 0, 0, Duration.ofMillis(600)), () -> 1, Clock.systemUTC(), null);
        Budget b = new Budget(Long.MAX_VALUE / 4);
        AutoCloseable running = hold(q, "e", "e/r", b);
        List<String> words = new CopyOnWriteArrayList<>();
        BuildQueue.Waiter live = new BuildQueue.Waiter("e", RequestClass.INTERACTIVE, Duration.ofMillis(100), words::add, "date=2026-09-30");
        long t0 = System.nanoTime();
        assertThatThrownBy(() -> q.enter("e/live", b, live)).isInstanceOfSatisfying(EngineException.class, x -> {
            assertThat(x.code()).isEqualTo("ENG-5025");
            assertThat(x.detail()).containsEntry("stage", "waiting for a build slot: 1st of 1 (1 building; the limit 1 is the cores (1 ÷ 4))")
                    .containsEntry("retry-after-seconds", "2").containsKeys("snapshot", "since");
            assertThat(x.getMessage()).contains("preparing date=2026-09-30 since ").contains("waiting for a build slot: 1st of 1");
        });
        assertThat(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - t0)).isBetween(90L, 500L);
        assertThat(words).contains("waiting for a build slot: 1st of 1 (1 building; the limit 1 is the cores (1 ÷ 4))");

        ExecutorService ex = Executors.newFixedThreadPool(2);
        List<String> order = new CopyOnWriteArrayList<>();
        Future<?> z = ex.submit(() -> run(q, "e/z", b, "e", order));
        waitFor(() -> waiting(q) == 2);                                 // the held place and z
        Future<?> again = ex.submit(() -> {
            try (BuildQueue.Ticket t = q.enter("e/live", b, new BuildQueue.Waiter("e", RequestClass.INTERACTIVE, Duration.ofSeconds(10), null, "d"))) {
                order.add("e/live");
            }
            return null;
        });
        Thread.sleep(100);
        running.close();
        again.get(10, TimeUnit.SECONDS);
        z.get(10, TimeUnit.SECONDS);
        assertThat(order).as("the held place comes before z").containsExactly("e/live", "e/z");
        ex.shutdown();
    }

    @Test
    void aHeldPlaceLeftTooLongIsDroppedAndTheNextWaiterGetsTheSlot() throws Exception {
        BuildQueue q = new BuildQueue(new BuildQueue.Settings(4, 0, 0, Duration.ofMillis(200)), () -> 1, Clock.systemUTC(), null);
        Budget b = new Budget(Long.MAX_VALUE / 4);
        AutoCloseable running = hold(q, "e", "e/r", b);
        assertThatThrownBy(() -> q.enter("e/live", b, new BuildQueue.Waiter("e", RequestClass.INTERACTIVE, Duration.ofMillis(50), null, "d")))
                .isInstanceOf(EngineException.class);
        Thread.sleep(400);
        ExecutorService ex = Executors.newFixedThreadPool(1);
        List<String> order = new CopyOnWriteArrayList<>();
        Future<?> z = ex.submit(() -> run(q, "e/z", b, "e", order));
        waitFor(() -> waiting(q) == 1);
        running.close();                                                // the held place is stepped over or dropped: z runs at once
        z.get(5, TimeUnit.SECONDS);
        assertThat(((Map<?, ?>) q.describe().get("counts")).get("abandoned")).isEqualTo(1L);
        ex.shutdown();
    }

    @Test
    void aWaitingThreadThatIsInterruptedGetsENG5010AndLeavesNoEntry() throws Exception {
        BuildQueue q = queue(4, 4, 0, 0);
        Budget b = new Budget(Long.MAX_VALUE / 4);
        AutoCloseable running = hold(q, "e", "e/r", b);
        java.util.concurrent.atomic.AtomicReference<String> code = new java.util.concurrent.atomic.AtomicReference<>();
        Thread t = new Thread(() -> {
            try {
                q.enter("e/w", b, batch("e"));
            } catch (EngineException x) {
                code.set(x.code());
            }
        });
        t.start();
        waitFor(() -> waiting(q) == 1);
        t.interrupt();
        t.join(5000);
        assertThat(code.get()).isEqualTo("ENG-5010");
        assertThat(waiting(q)).isZero();
        running.close();
    }

    @Test
    void theLearnedSizeIsTheLargestOfTheLastEightBuildsOnTheBuildsOwnThread() throws Exception {
        BuildQueue q = queue(4, 4, 0, 0);
        Budget b = new Budget(1L << 31);
        long mb = 1 << 20;
        learn(q, "e", b, 64 * mb);
        assertThat(fit(q, "e")).containsEntry("learnedBytes", 64 * mb);
        for (int i = 0; i < 8; i++) {
            learn(q, "e", b, 8 * mb);
        }
        assertThat(fit(q, "e")).containsEntry("learnedBytes", 8 * mb);
        Thread other = new Thread(() -> {
            try {
                b.reserve(1024 * mb, "elsewhere").close();
            } catch (EngineException x) {
                throw new IllegalStateException(x);
            }
        });
        try (BuildQueue.Ticket t = q.enter("e/x", b, batch("e"))) {
            other.start();
            other.join();
        }
        assertThat(fit(q, "e")).as("a reservation on another thread is not the build's").containsEntry("learnedBytes", 8 * mb);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> fit(BuildQueue q, String engine) {
        return (Map<String, Object>) ((Map<String, Object>) q.describe().get("memoryFit")).get(engine);
    }

    @SuppressWarnings("unchecked")
    @Test
    void forceAboveTheMemoryFitIsAWarningWithTheExactWords() throws Exception {
        long mb = 1 << 20;
        BuildQueue q = queue(24, 4, 0, 4);
        Budget b = room(250 * mb, 100 * mb);                                  // 150 MB of room
        learn(q, "e", b, 100 * mb);
        assertThat((List<Object>) q.describe().get("warnings")).containsExactly("drishti.engine-lib.builds.force is 4, above the memory fit 1 of e (a build "
                + "reserves about 100 MB; 150 MB are free in its budget): its builds may be refused for memory (ENG-5002)");
        BuildQueue one = queue(24, 4, 0, 1);
        learn(one, "e", b, 100 * mb);
        assertThat((List<?>) one.describe().get("warnings")).isEmpty();
    }

    @Test
    void aWaitersWordsFollowItsPlaceThenTheBuild() throws Exception {
        BuildQueue q = queue(4, 4, 0, 0);
        Budget b = new Budget(Long.MAX_VALUE / 4);
        AutoCloseable running = hold(q, "e", "e/r", b);
        List<String> words = new CopyOnWriteArrayList<>();
        ExecutorService ex = Executors.newFixedThreadPool(3);
        Future<?> a = ex.submit(() -> run(q, "e/a", b, "e", new ArrayList<>()));
        waitFor(() -> waiting(q) == 1);
        Future<?> w = ex.submit(() -> {
            try (BuildQueue.Ticket t = q.enter("e/w", b, new BuildQueue.Waiter("e", RequestClass.BATCH, null, words::add, "d").withName("book"))) {
                return null;
            }
        });
        waitFor(() -> waiting(q) == 2);
        running.close();
        a.get(10, TimeUnit.SECONDS);
        w.get(10, TimeUnit.SECONDS);
        assertThat(words).containsSubsequence("waiting for a build slot: 2nd of 2 (1 building; the limit 1 is the cores (4 ÷ 4))", "building book: slot 1 of 1");
        ex.shutdown();
    }
}
