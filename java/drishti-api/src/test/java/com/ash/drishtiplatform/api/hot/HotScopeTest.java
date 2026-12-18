/*
 * Project Drishti · Any data. Any domain. One grammar.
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
package com.ash.drishtiplatform.api.hot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** The ambient hot reader scope (i12 H8-4): holds given back at the scope's end, whatever way it ends; no scope: strict refuses, else counts. */
class HotScopeTest {

    private final boolean strictBefore = HotScope.strict();

    @AfterEach
    void restore() {
        HotScope.strict(strictBefore);
        HotScope.onUnscoped(null);
    }

    /** A counter standing for an open book's readers: take counts one, the release gives it back. */
    private static java.util.function.Supplier<Runnable> count(AtomicInteger readers) {
        return () -> {
            readers.incrementAndGet();
            return readers::decrementAndGet;
        };
    }

    @Test
    void aNormalEndGivesEveryHoldBack() {
        AtomicInteger a = new AtomicInteger();
        AtomicInteger b = new AtomicInteger();
        Object ka = new Object();
        Object kb = new Object();
        try (HotScope s = HotScope.open("GET /api/v1/var")) {
            assertThat(HotScope.hold(ka, "test", count(a))).isTrue();
            assertThat(HotScope.hold(kb, "test", count(b))).isTrue();
            assertThat(a.get() + b.get()).isEqualTo(2);
            assertThat(HotScope.readers(ka)).extracting(HotScope.Reader::scope).containsExactly("GET /api/v1/var");
        }
        assertThat(a.get() + b.get()).isZero();
        assertThat(HotScope.readers(ka)).isEmpty();
        assertThat(HotScope.active()).isFalse();
    }

    @Test
    void anExceptionInTheBodyGivesEveryHoldBack() {
        AtomicInteger a = new AtomicInteger();
        Object k = new Object();
        assertThatThrownBy(() -> {
            try (HotScope s = HotScope.open("job")) {
                HotScope.hold(k, "test", count(a));
                throw new IllegalArgumentException("the reader failed");
            }
        }).isInstanceOf(IllegalArgumentException.class);
        assertThat(a.get()).isZero();
        assertThat(HotScope.active()).isFalse();
    }

    @Test
    void aReleaseThatThrowsDoesNotStopTheOthers() {
        AtomicInteger a = new AtomicInteger();
        Object k1 = new Object();
        Object k2 = new Object();
        HotScope s = HotScope.open("job");
        HotScope.hold(k1, "test", () -> () -> {
            throw new IllegalStateException("release failed");
        });
        HotScope.hold(k2, "test", count(a));
        assertThatThrownBy(s::close).isInstanceOf(IllegalStateException.class);
        assertThat(a.get()).isZero();
        assertThat(HotScope.active()).isFalse();
    }

    @Test
    void aNestedOpenJoinsTheOuterScopeAndItsCloseDoesNothing() {
        AtomicInteger a = new AtomicInteger();
        Object k = new Object();
        try (HotScope outer = HotScope.open("request")) {
            try (HotScope inner = HotScope.open("inner")) {
                assertThat(inner.name()).isEqualTo("request");
                HotScope.hold(k, "test", count(a));
            }
            assertThat(a.get()).isEqualTo(1);                          // still held: the inner close did nothing
            assertThat(HotScope.active()).isTrue();
        }
        assertThat(a.get()).isZero();
    }

    @Test
    void theSameKeyIsHeldOncePerScope() {
        AtomicInteger a = new AtomicInteger();
        Object k = new Object();
        try (HotScope s = HotScope.open("request")) {
            for (int i = 0; i < 5; i++) {
                assertThat(HotScope.hold(k, "test", count(a))).isTrue();
            }
            assertThat(a.get()).isEqualTo(1);
        }
        assertThat(a.get()).isZero();
    }

    @Test
    void aRefusedTakeIsNotHeldAndIsAskedAgain() {
        Object k = new Object();
        AtomicInteger a = new AtomicInteger();
        try (HotScope s = HotScope.open("request")) {
            assertThat(HotScope.hold(k, "test", () -> null)).isFalse();
            assertThat(HotScope.hold(k, "test", count(a))).isTrue();   // a refusal kept nothing: the next take runs
            assertThat(a.get()).isEqualTo(1);
        }
        assertThat(a.get()).isZero();
    }

    @Test
    void carryBindsTheSameScopeOnAWorkerWithoutClosingIt() throws Exception {
        AtomicInteger a = new AtomicInteger();
        Object k = new Object();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try (HotScope s = HotScope.open("request")) {
            List<java.util.concurrent.Future<?>> fs = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                fs.add(pool.submit(HotScope.carry(() -> {
                    assertThat(HotScope.currentName()).isEqualTo("request");
                    HotScope.hold(k, "worker", count(a));
                })));
            }
            for (var f : fs) {
                f.get(5, TimeUnit.SECONDS);
            }
            assertThat(a.get()).isEqualTo(1);                          // held once by the one scope the workers share
            assertThat(pool.submit(HotScope::active).get(5, TimeUnit.SECONDS)).isFalse();   // the worker is unbound again
        } finally {
            pool.shutdownNow();
        }
        assertThat(a.get()).isZero();
    }

    @Test
    void aDetachedScopeEndsOnlyWhenItsAsyncEndClosesIt() throws Exception {
        AtomicInteger a = new AtomicInteger();
        Object k = new Object();
        HotScope s = HotScope.open("GET /api/v1/stream");
        HotScope.hold(k, "test", count(a));
        HotScope later = s.detach();
        s.close();                                                     // the handler returned: the stream still reads
        assertThat(HotScope.active()).isFalse();
        assertThat(a.get()).isEqualTo(1);
        assertThat(HotScope.readers(k)).hasSize(1);
        Thread t = new Thread(later::close);                            // the async listener's thread
        t.start();
        t.join(5000);
        assertThat(a.get()).isZero();
        assertThat(HotScope.readers(k)).isEmpty();
    }

    @Test
    void readersListsTheOldestScopeFirst() throws Exception {
        Object k = new Object();
        AtomicInteger a = new AtomicInteger();
        HotScope first = HotScope.open("slow report");
        HotScope.hold(k, "test", count(a));
        HotScope parked = first.detach();
        Thread.sleep(5);
        try (HotScope second = HotScope.open("quick page")) {
            HotScope.hold(k, "test", count(a));
            assertThat(HotScope.readers(k)).extracting(HotScope.Reader::scope).containsExactly("slow report", "quick page");
        }
        parked.close();
        assertThat(a.get()).isZero();
    }

    @Test
    void noScopeStrictRefusesNamingTheSiteAndTheThread() {
        HotScope.strict(true);
        AtomicInteger a = new AtomicInteger();
        assertThatThrownBy(() -> HotScope.hold(new Object(), "VarService.date", count(a)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("VarService.date").hasMessageContaining(Thread.currentThread().getName());
        assertThat(a.get()).isZero();
    }

    @Test
    void noScopeNotStrictCountsTheReadAndWarnsOncePerSite() {
        HotScope.strict(false);
        List<String> warned = new ArrayList<>();
        HotScope.onUnscoped(warned::add);
        AtomicInteger a = new AtomicInteger();
        long before = HotScope.unscopedReads();
        String site = "HotScopeTest.site-" + System.nanoTime();
        assertThat(HotScope.hold(new Object(), site, count(a))).isTrue();
        assertThat(HotScope.hold(new Object(), site, count(a))).isTrue();
        assertThat(HotScope.unscopedReads() - before).isEqualTo(2);
        assertThat(warned).hasSize(1);
        assertThat(warned.get(0)).contains(site);
        assertThat(a.get()).isZero();                                  // uncounted: taken and given back at once
        assertThat(HotScope.hold(new Object(), site, () -> null)).isFalse();   // a book with no lease left is still asked again
    }
}
