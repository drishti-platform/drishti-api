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
package com.ash.drishtiplatform.api.engine.math;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ash.drishtiplatform.api.engine.Columns;
import com.ash.drishtiplatform.api.engine.DoubleVectors;
import com.ash.drishtiplatform.api.engine.EngineException;
import com.ash.drishtiplatform.api.engine.Lease;
import com.ash.drishtiplatform.api.engine.RowSet;
import com.ash.drishtiplatform.api.engine.VectorViews;
import com.ash.drishtiplatform.math.core.MathException;
import com.ash.drishtiplatform.math.core.Vec;
import com.ash.drishtiplatform.math.memory.Span;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.DoubleBuffer;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

class MathViewsTest {
    /** An engine lease the test can close. */
    static final class TestLease implements Lease {
        final AtomicBoolean open = new AtomicBoolean(true);

        @Override
        public String version() {
            return "v9";
        }

        @Override
        public boolean open() {
            return open.get();
        }
    }

    private static DoubleBuffer direct(double... v) {
        DoubleBuffer b = ByteBuffer.allocateDirect(v.length * 8).order(ByteOrder.nativeOrder()).asDoubleBuffer();
        b.put(v);
        b.clear();
        return b;
    }

    private static final double[] DATA = {1, 2, 3, 4, 10, 20, 30, 40, 100, 200, 300, 400};

    @Test
    void aRowIsTheHostsMemoryNotACopy() throws Exception {
        DoubleBuffer all = direct(DATA);
        DoubleVectors v = VectorViews.doubles(all, 4, new TestLease());
        Vec row = MathViews.row(v, 1);
        assertThat(row.length()).isEqualTo(4);
        assertThat(row.get(0)).isEqualTo(10.0);
        assertThat(row.get(3)).isEqualTo(40.0);
        all.put(4, 11.5);                                   // written through the host's buffer after the view was made
        assertThat(row.get(0)).isEqualTo(11.5);
    }

    @Test
    void rowsAreOneSpanInAscendingOrder() throws Exception {
        DoubleVectors v = VectorViews.doubles(direct(DATA), 4, new TestLease());
        Span s = MathViews.rows(v, RowSet.of(2, 0));
        assertThat(s.length()).isEqualTo(8);
        assertThat(s.get(0)).isEqualTo(1.0);
        assertThat(s.get(4)).isEqualTo(100.0);
        assertThat(s.get(7)).isEqualTo(400.0);
    }

    @Test
    void aNumericColumnReadsNullAsNaN() throws Exception {
        java.util.BitSet nulls = new java.util.BitSet();
        nulls.set(1);
        Columns c = VectorViews.columns(3, Map.of("X", new double[] {1.5, Double.NaN, 3.5}), Map.of("X", nulls), new TestLease());
        Vec x = MathViews.numbers(c, "X");
        assertThat(x.length()).isEqualTo(3);
        assertThat(x.get(0)).isEqualTo(1.5);
        assertThat(Double.isNaN(x.get(1))).isTrue();
        assertThat(x.get(2)).isEqualTo(3.5);
    }

    @Test
    void afterTheLeaseClosedNewViewsRefuseAndAnOldSpanFailsInWords() throws Exception {
        TestLease lease = new TestLease();
        DoubleVectors v = VectorViews.doubles(direct(DATA), 4, lease);
        Columns c = VectorViews.columns(1, Map.of("X", new double[] {1.5}), Map.of(), lease);
        Span before = MathViews.rows(v, RowSet.all(3));
        assertThat(before.get(0)).isEqualTo(1.0);
        lease.open.set(false);
        assertThatThrownBy(() -> MathViews.row(v, 0)).isInstanceOf(EngineException.class).hasMessageContaining("unloaded");
        assertThatThrownBy(() -> MathViews.rows(v, RowSet.all(3))).isInstanceOf(EngineException.class);
        assertThatThrownBy(() -> MathViews.numbers(c, "X")).isInstanceOf(EngineException.class);
        assertThat(((EngineException) catchEx(() -> MathViews.row(v, 0))).code()).isEqualTo("ENG-5024");
        assertThatThrownBy(() -> before.get(0)).isInstanceOf(MathException.class);
    }

    private static Exception catchEx(ThrowingRunnable r) {
        try {
            r.run();
        } catch (Exception e) {
            return e;
        }
        throw new AssertionError("no exception");
    }

    interface ThrowingRunnable {
        void run() throws Exception;
    }
}
