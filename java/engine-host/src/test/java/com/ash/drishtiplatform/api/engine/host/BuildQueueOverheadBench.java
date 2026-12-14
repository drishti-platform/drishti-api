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

import com.ash.drishtiplatform.api.engine.RequestClass;
import java.time.Clock;
import java.time.Duration;
import java.util.Arrays;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** An uncontended {@code enter} and {@code close}: the queue's own cost on a build. p50 at most 50 microseconds, p99 at most 200. */
@Tag("load")
class BuildQueueOverheadBench {

    @Test
    void uncontendedEnterAndCloseCostMicroseconds() throws Exception {
        BuildQueue q = new BuildQueue(new BuildQueue.Settings(4, 0, 0, Duration.ofSeconds(30)), () -> 24, Clock.systemUTC(), null);
        Budget b = new Budget(1L << 40);
        BuildQueue.Waiter w = new BuildQueue.Waiter("e", RequestClass.BATCH, null, s -> { }, "d").withName("b");
        for (int i = 0; i < 50_000; i++) {
            q.enter("e/k", b, w).close();
        }
        long[] ns = new long[100_000];
        for (int i = 0; i < ns.length; i++) {
            long t0 = System.nanoTime();
            q.enter("e/k", b, w).close();
            ns[i] = System.nanoTime() - t0;
        }
        Arrays.sort(ns);
        long p50 = ns[ns.length / 2] / 1000;
        long p99 = ns[ns.length * 99 / 100] / 1000;
        System.out.println("build-queue-enter-close-us p50=" + p50 + " p99=" + p99);
        assertThat(p50).isLessThanOrEqualTo(50);
        assertThat(p99).isLessThanOrEqualTo(200);
    }
}
