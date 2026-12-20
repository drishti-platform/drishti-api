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
import com.ash.drishtiplatform.api.engine.Descriptor;
import com.ash.drishtiplatform.api.engine.Engine;
import com.ash.drishtiplatform.api.engine.EngineContext;
import com.ash.drishtiplatform.api.engine.EngineException;
import com.ash.drishtiplatform.api.engine.Inputs;
import com.ash.drishtiplatform.api.engine.Request;
import com.ash.drishtiplatform.api.engine.Session;
import com.ash.drishtiplatform.api.engine.Snapshot;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class SessionsTest {

    /** An engine whose sessions count themselves. */
    static class Counting implements Engine {
        final AtomicInteger opened = new AtomicInteger();
        final AtomicInteger closed = new AtomicInteger();
        /** While set, a session open waits for it: a test holds an opening to see the state before it ends (no race with the host thread). */
        volatile java.util.concurrent.CountDownLatch hold;
        /** While set, a session open fails with it. */
        volatile EngineException refuse;

        @Override public Descriptor descriptor() { return null; }
        @Override public void init(EngineContext context) { }
        @Override public void start() { }
        @Override public void suspend() { }
        @Override public void resume() { }
        @Override public Session session(Snapshot snapshot, Inputs inputs, Control control) throws EngineException {
            java.util.concurrent.CountDownLatch h = hold;
            if (h != null) {
                try {
                    h.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            EngineException r = refuse;
            if (r != null) {
                throw r;
            }
            opened.incrementAndGet();
            return new Session() {
                @Override public Snapshot snapshot() { return snapshot; }
                @Override public long memoryBytes() { return 1; }
                @Override public Answer ask(Request request, Control c) { return null; }
                @Override public void close() { closed.incrementAndGet(); }
            };
        }
        @Override public com.ash.drishtiplatform.api.engine.Health health() { return com.ash.drishtiplatform.api.engine.Health.up(java.time.Instant.EPOCH); }
        @Override public com.ash.drishtiplatform.api.engine.EngineStats stats() { return com.ash.drishtiplatform.api.engine.EngineStats.empty(java.time.Instant.EPOCH); }
        @Override public void shutdown() { }
    }

    private static Sessions.Key key(String date) {
        return new Sessions.Key(Snapshot.of(Map.of("date", date)), null);
    }

    @Test
    void oneSessionPerKeyKeptWhileHotAllowsAndNeverClosedWhileLeased() throws Exception {
        Counting c = new Counting();
        EngineInstance inst = new EngineInstance("count", c, getClass().getClassLoader());
        inst.boot(null);
        try (Sessions s = new Sessions(inst, 2, k -> null)) {
            s.grace(java.time.Duration.ZERO);
            Sessions.Lease a = s.lease(key("2026-01-13"), HostControl.open());
            s.lease(key("2026-01-13"), HostControl.open()).close();
            assertThat(c.opened.get()).isEqualTo(1);
            s.lease(key("2026-01-14"), HostControl.open()).close();
            s.lease(key("2026-01-15"), HostControl.open()).close();
            assertThat(c.closed.get()).isEqualTo(1);                     // the 14th left; the 13th is leased
            assertThat(s.keys()).contains(key("2026-01-13"));
            a.close();
            java.util.concurrent.CountDownLatch successorOpens = new java.util.concurrent.CountDownLatch(1);
            c.hold = successorOpens;                                      // the successor's open waits here: the stale session is certain to answer first
            s.stale(Snapshot.of(Map.of("date", "2026-01-15")));
            try (Sessions.Lease stale = s.lease(key("2026-01-15"), HostControl.open())) {
                assertThat(stale.note()).as("the stale session answers, said so, while its successor opens").contains("being prepared");
            }
            successorOpens.countDown();
            awaitOpened(c, 4);
            await(() -> s.states().stream().allMatch(x -> x.state().equals("ready")));
            try (Sessions.Lease fresh = s.lease(key("2026-01-15"), HostControl.open())) {
                assertThat(fresh.note()).as("swapped once the successor was ready").isNull();
            }
        }
        assertThat(c.closed.get()).isEqualTo(c.opened.get());
    }

    /** The grace (i9b P1): two dates asked in turn with {@code hot: 1} open two sessions, not one per ask; the grace ends at the first use after. */
    @Test
    void aSnapshotUsedWithinTheGraceIsNotEvictedForCountAndLeavesAtTheFirstUseAfter() throws Exception {
        Counting c = new Counting();
        EngineInstance inst = new EngineInstance("count", c, getClass().getClassLoader());
        inst.boot(null);
        java.util.concurrent.atomic.AtomicLong now = new java.util.concurrent.atomic.AtomicLong(1_000_000_000_000L);
        try (Sessions s = new Sessions(inst, 1, k -> null)) {
            s.clock = now::get;
            for (int i = 0; i < 100; i++) {
                s.lease(key("2026-01-13"), HostControl.open()).close();
                s.lease(key("2026-01-14"), HostControl.open()).close();
                now.addAndGet(1_000_000L);
            }
            assertThat(c.opened.get()).as("two sessions, not 200").isEqualTo(2);
            assertThat(c.closed.get()).isZero();
            now.addAndGet(Sessions.DEFAULT_GRACE.toNanos() + 1);          // both idle past the grace: the next use closes the one beyond hot
            s.lease(key("2026-01-14"), HostControl.open()).close();
            assertThat(s.keys()).containsExactly(key("2026-01-14"));
            assertThat(c.closed.get()).isEqualTo(1);
        }
    }

    /** Memory wins: the budget's request closes a snapshot inside its grace at once. */
    @Test
    void aBudgetRequestEvictsInsideTheGrace() throws Exception {
        Counting c = new Counting();
        EngineInstance inst = new EngineInstance("count", c, getClass().getClassLoader());
        inst.boot(null);
        try (Sessions s = new Sessions(inst, 1, k -> null)) {
            s.lease(key("2026-01-13"), HostControl.open()).close();
            s.lease(key("2026-01-14"), HostControl.open()).close();
            assertThat(s.keys()).hasSize(2);
            s.yieldWarm(1);
            assertThat(s.keys()).as("the least recent left at once").containsExactly(key("2026-01-14"));
            s.target(1);                                                  // a byte target below the weight of the open session
            s.lease(key("2026-01-15"), HostControl.open()).close();
            assertThat(s.keys()).as("the target ignores the grace").containsExactly(key("2026-01-15"));
        }
    }

    @Test
    void aZeroGraceEvictsAtOnce() throws Exception {
        Counting c = new Counting();
        EngineInstance inst = new EngineInstance("count", c, getClass().getClassLoader());
        inst.boot(null);
        try (Sessions s = new Sessions(inst, 1, k -> null)) {
            s.grace(java.time.Duration.ZERO);
            s.lease(key("2026-01-13"), HostControl.open()).close();
            s.lease(key("2026-01-14"), HostControl.open()).close();
            assertThat(s.keys()).containsExactly(key("2026-01-14"));
        }
    }

    /** {@code hot} counts snapshots: two viewers of one date stay open together; another date closes the first whole; viewers bounded. */
    @Test
    void hotCountsSnapshotsSoTwoViewersOfOneDateNeverEvictEachOther() throws Exception {
        Counting c = new Counting();
        EngineInstance inst = new EngineInstance("count", c, getClass().getClassLoader());
        inst.boot(null);
        Snapshot d13 = Snapshot.of(Map.of("date", "2026-01-13"));
        Snapshot d14 = Snapshot.of(Map.of("date", "2026-01-14"));
        try (Sessions s = new Sessions(inst, 1, 2, k -> null, k -> { })) {
            s.grace(java.time.Duration.ZERO);
            for (int i = 0; i < 3; i++) {                                  // two viewers alternating on one date: opened once each
                s.lease(new Sessions.Key(d13, "admin"), HostControl.open()).close();
                s.lease(new Sessions.Key(d13, "desk"), HostControl.open()).close();
            }
            assertThat(c.opened.get()).isEqualTo(2);
            assertThat(c.closed.get()).isZero();
            s.lease(new Sessions.Key(d13, "third"), HostControl.open()).close();   // a third viewer: the least recent (admin) leaves
            assertThat(s.keys()).containsExactlyInAnyOrder(new Sessions.Key(d13, "desk"), new Sessions.Key(d13, "third"));
            s.lease(new Sessions.Key(d14, "admin"), HostControl.open()).close();   // another date: the 13th leaves whole
            assertThat(s.keys()).containsExactly(new Sessions.Key(d14, "admin"));
        }
    }

    /** A discarded session answers no new lease, stale or not; it closes after its last call and the next ask opens a new one. */
    @Test
    void aDiscardedSessionIsNeverServedAgainAndClosesAfterItsLastCall() throws Exception {
        Counting c = new Counting();
        EngineInstance inst = new EngineInstance("count", c, getClass().getClassLoader());
        inst.boot(null);
        try (Sessions s = new Sessions(inst, 1, k -> null)) {
            Session first;
            try (Sessions.Lease l = s.lease(key("2026-01-13"), HostControl.open())) {
                first = l.session();
                s.stale(key("2026-01-13").snapshot());
                assertThat(s.discard(first)).isTrue();
                assertThat(c.closed.get()).as("not while a call holds it").isZero();
            }
            assertThat(c.closed.get()).isEqualTo(1);
            try (Sessions.Lease l = s.lease(key("2026-01-13"), HostControl.open())) {
                assertThat(l.session()).isNotSameAs(first);
                assertThat(l.note()).as("a new session, not the stale one").isNull();
            }
        }
    }

    @Test
    void theHostIsToldEachSessionThatClosesOnce() throws Exception {
        Counting c = new Counting();
        EngineInstance inst = new EngineInstance("count", c, getClass().getClassLoader());
        inst.boot(null);
        java.util.List<Sessions.Key> told = new java.util.concurrent.CopyOnWriteArrayList<>();
        try (Sessions s = new Sessions(inst, 1, k -> null, told::add)) {
            s.grace(java.time.Duration.ZERO);
            s.lease(key("2026-01-13"), HostControl.open()).close();
            s.lease(key("2026-01-14"), HostControl.open()).close();        // the 13th evicted
            assertThat(told).containsExactly(key("2026-01-13"));
            s.stale(Snapshot.of(Map.of("date", "2026-01-14")));
            s.lease(key("2026-01-14"), HostControl.open()).close();        // the stale 14th retired once its successor (opening on a host thread) is in
            await(() -> told.size() >= 2);
            assertThat(told).containsExactly(key("2026-01-13"), key("2026-01-14"));
        }
        assertThat(told).hasSize(3);                                       // and the last with every session
    }

    /** ENGINE_SPEC 7.2 rule 5: an open longer than the caller's wait answers ENG-5025 with the stage; the open goes on; then it is ready. */
    @Test
    void aCallerWaitsForAnOpeningSessionAtMostItsOpenWaitThenIsToldPreparing() throws Exception {
        java.util.concurrent.CountDownLatch go = new java.util.concurrent.CountDownLatch(1);
        Counting slow = new Counting() {
            @Override public Session session(Snapshot snapshot, Inputs inputs, Control control) throws EngineException {
                control.progress(0.5, "reading 50 of 100 rows");
                try {
                    go.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return super.session(snapshot, inputs, control);
            }
        };
        EngineInstance inst = new EngineInstance("slow", slow, getClass().getClassLoader());
        inst.boot(null);
        try (Sessions s = new Sessions(inst, 2, k -> null)) {
            long t0 = System.nanoTime();
            assertThatThrownBy(() -> s.lease(key("2026-01-13"), HostControl.open(), java.time.Duration.ofMillis(200)))
                    .isInstanceOf(com.ash.drishtiplatform.api.engine.EngineException.class).hasMessageContaining("preparing").hasMessageContaining("reading 50 of 100 rows")
                    .satisfies(e -> assertThat(((com.ash.drishtiplatform.api.engine.EngineException) e).code()).isEqualTo("ENG-5025"));
            assertThat((System.nanoTime() - t0) / 1_000_000).isLessThan(2_000);
            assertThat(s.states()).singleElement().satisfies(x -> assertThat(x.state()).isEqualTo("opening"));
            go.countDown();
            try (Sessions.Lease l = s.lease(key("2026-01-13"), HostControl.open(), java.time.Duration.ofSeconds(5))) {
                assertThat(l.session()).isNotNull();
            }
            assertThat(slow.opened.get()).as("one open for both callers").isEqualTo(1);
        }
    }

    @Test
    void aPreparationBuildsTheNewVersionWhileTheOthersKeepTheStaleAnswersUntilItEnds() throws Exception {
        Counting c = new Counting();
        EngineInstance inst = new EngineInstance("count", c, getClass().getClassLoader());
        inst.boot(null);
        try (Sessions s = new Sessions(inst, 1, k -> null)) {
            Sessions.Key k = key("2026-01-20");
            Session first;
            try (Sessions.Lease l = s.lease(k, HostControl.open())) {
                first = l.session();
            }
            s.stale(k.snapshot());
            try (Sessions.Lease prep = s.lease(k, HostControl.open(), null, true)) {
                assertThat(prep.session()).as("the preparation's session is the new version").isNotSameAs(first);
                assertThat(prep.note()).isNull();
                try (Sessions.Lease other = s.lease(k, HostControl.open(), java.time.Duration.ofSeconds(2))) {
                    assertThat(other.session()).as("held back: the others keep the stale session").isSameAs(first);
                    assertThat(other.note()).contains("being prepared");
                }
                s.prepared(k.snapshot());
                try (Sessions.Lease after = s.lease(k, HostControl.open(), java.time.Duration.ofSeconds(2))) {
                    assertThat(after.session()).isSameAs(prep.session());
                    assertThat(after.note()).isNull();
                }
            }
            await(() -> c.closed.get() == 1);                           // the stale one closed after its last call
        }
    }

    /** 7.2 rule 4: a newer version that cannot be opened leaves its reason on every answer of the old one, until a later version opens. */
    @Test
    void aNewerVersionThatCannotBeOpenedIsSaidWithItsReasonUntilALaterOneOpens() throws Exception {
        Counting c = new Counting();
        EngineInstance inst = new EngineInstance("count", c, getClass().getClassLoader());
        inst.boot(null);
        try (Sessions s = new Sessions(inst, 2, k -> null)) {
            Sessions.Key k = key("2026-01-13");
            s.lease(k, HostControl.open()).close();
            c.refuse = new EngineException("ENG-5025", EngineException.Kind.UNAVAILABLE, "items moved while it opened");
            s.stale(k.snapshot());
            try (Sessions.Lease l = s.lease(k, HostControl.open())) {
                assertThat(l.older().failed()).isFalse();
                assertThat(l.note()).startsWith("PREVIOUS_VERSION since ").contains("2026-01-13", "is being prepared; this answer is of the version of ");
            }
            await(() -> s.states().size() == 1);
            assertThat(s.newerFailed(k)).as("an input that moved again says nothing of the version").isFalse();

            c.refuse = new EngineException("ENG-2010", EngineException.Kind.UNAVAILABLE, "trade T-17 of desk X\n has no price");
            s.lease(k, HostControl.open()).close();
            await(() -> s.newerFailed(k));
            java.time.Instant first;
            try (Sessions.Lease l = s.lease(k, HostControl.open())) {
                first = l.older().since();
                assertThat(l.older().failed()).isTrue();
                assertThat(l.older().code()).isEqualTo("ENG-2010");
                assertThat(l.note()).startsWith("NEWER_VERSION_FAILED since ").contains(": ENG-2010 ", "; this answer is of the version of ")
                        .as("the failure's words may quote the data").doesNotContain("T-17");
                assertThat(l.older().text(true)).startsWith("NEWER_VERSION_FAILED since ").contains("ENG-2010 trade T-17 of desk X has no price;");
            }
            assertThat(s.states()).anySatisfy(x -> assertThat(x.stage()).contains("T-17"));
            await(() -> s.states().size() == 1);
            c.refuse = new EngineException("ENG-9000", EngineException.Kind.FAILED, "another reason");
            s.lease(k, HostControl.open()).close();
            await(() -> s.states().size() == 1);
            try (Sessions.Lease l = s.lease(k, HostControl.open())) {
                assertThat(l.older().since()).as("the first failure stands").isEqualTo(first);
                assertThat(l.older().code()).isEqualTo("ENG-2010");
            }
            await(() -> s.states().size() == 1);
            c.refuse = null;
            s.lease(k, HostControl.open()).close();
            await(() -> !s.isStale(k));
            try (Sessions.Lease l = s.lease(k, HostControl.open())) {
                assertThat(l.older()).isNull();
                assertThat(l.note()).isNull();
            }
        }
    }

    private static void awaitOpened(Counting c, int n) throws InterruptedException {
        await(() -> c.opened.get() >= n);
    }

    private static void await(java.util.function.BooleanSupplier done) throws InterruptedException {
        long until = System.nanoTime() + 5_000_000_000L;
        while (!done.getAsBoolean() && System.nanoTime() < until) {
            Thread.sleep(10);
        }
        assertThat(done.getAsBoolean()).isTrue();
    }
}
