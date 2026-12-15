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

import com.ash.drishtiplatform.api.engine.MemoryBudget;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/** The room a reservation could take now, and the tally of the build on this thread. */
class BudgetRoomTest {

    @Test
    void roomOfAStandaloneBudget() throws Exception {
        Budget b = new Budget(1000);
        assertThat(b.room()).isEqualTo(1000);
        try (MemoryBudget.Reservation r = b.reserve(400, "x")) {
            assertThat(b.room()).isEqualTo(600);
        }
        assertThat(b.room()).isEqualTo(1000);
    }

    @Test
    void roomInAPoolAtTheFloorBetweenAndFull() throws Exception {
        BudgetPool pool = new BudgetPool(2000);
        Budget a = new Budget(500, 1500, pool);
        Budget b = new Budget(500, 1500, pool);
        assertThat(a.room()).as("floor 500 and the pool's free 2000 -> up to the ceiling 1500").isEqualTo(1500);
        try (MemoryBudget.Reservation r = a.reserve(500, "floor")) {
            assertThat(a.room()).as("at the floor: the loan, up to the ceiling").isEqualTo(1000);
            try (MemoryBudget.Reservation r2 = a.reserve(700, "loan")) {
                assertThat(a.room()).isEqualTo(300);
                assertThat(b.room()).as("the pool has 800 free").isEqualTo(800);
            }
        }
        try (MemoryBudget.Reservation r = a.reserve(1500, "all")) {
            assertThat(a.room()).isZero();
            assertThat(b.room()).as("pool 2000 less 1500, the floor of b is 500").isEqualTo(500);
        }
    }

    @Test
    void theTallyCountsReserveResizeAndCloseOnTheThreadThatSetItAndNothingElse() throws Exception {
        Budget b = new Budget(10_000);
        long[] tally = new long[2];
        Budget.BUILD_TALLY.set(tally);
        try {
            MemoryBudget.Reservation r = b.reserve(100, "a");
            assertThat(tally).containsExactly(100, 100);
            r.resize(300);
            assertThat(tally).containsExactly(300, 300);
            r.resize(50);
            assertThat(tally).containsExactly(50, 300);
            r.close();
            assertThat(tally).containsExactly(0, 300);
            AtomicReference<Throwable> other = new AtomicReference<>();
            Thread t = new Thread(() -> {
                try {
                    b.reserve(5000, "elsewhere").close();
                } catch (Throwable x) {
                    other.set(x);
                }
            });
            t.start();
            t.join();
            assertThat(other.get()).isNull();
            assertThat(tally).as("another thread is not counted").containsExactly(0, 300);
        } finally {
            Budget.BUILD_TALLY.remove();
        }
    }
}
