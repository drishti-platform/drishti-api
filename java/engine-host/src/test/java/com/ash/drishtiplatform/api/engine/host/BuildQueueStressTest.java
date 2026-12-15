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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** 64 threads and 400 builds over 6 keys and 3 engines at limit 3: never more than 3 at once, all complete, nobody left waiting. */
class BuildQueueStressTest {

    @Test
    void neverMoreThanTheLimitAtOnceAndEveryBuildCompletes() throws Exception {
        BuildQueue q = new BuildQueue(new BuildQueue.Settings(4, 0, 3, Duration.ofSeconds(30)), () -> 24, Clock.systemUTC(), null);
        List<Budget> budgets = List.of(new Budget(1L << 40), new Budget(1L << 40), new Budget(1L << 40));
        AtomicInteger now = new AtomicInteger();
        AtomicInteger most = new AtomicInteger();
        ExecutorService ex = Executors.newFixedThreadPool(64);
        List<Future<?>> fs = new ArrayList<>();
        for (int i = 0; i < 400; i++) {
            int n = i;
            fs.add(ex.submit(() -> {
                Random r = new Random(n);
                int engine = r.nextInt(3);
                BuildQueue.Waiter w = new BuildQueue.Waiter("e" + engine, RequestClass.BATCH, null, s -> { }, "d").withName("b");
                try (BuildQueue.Ticket t = q.enter("e" + engine + "/" + r.nextInt(6), budgets.get(engine), w)) {
                    most.accumulateAndGet(now.incrementAndGet(), Math::max);
                    Thread.sleep(r.nextInt(3));
                    now.decrementAndGet();
                }
                return null;
            }));
        }
        for (Future<?> f : fs) {
            f.get(30, TimeUnit.SECONDS);
        }
        ex.shutdown();
        assertThat(most.get()).isLessThanOrEqualTo(3);
        Map<String, Object> d = q.describe();
        assertThat(((Map<?, ?>) d.get("counts")).get("admitted")).isEqualTo(400L);
        assertThat(((Map<?, ?>) d.get("counts")).get("completed")).isEqualTo(400L);
        assertThat((List<?>) d.get("waiting")).isEmpty();
        assertThat((List<?>) d.get("running")).isEmpty();
    }
}
