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
package com.ash.drishtiplatform.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.api.engine.DoubleVectors;
import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The default {@code SourcePlugin.bulk} answers from {@code columns} and {@code vectors} with the engine API's views and loses nothing. */
class BulkDefaultTest {

    private static final LocalDate D = LocalDate.of(2026, 12, 1);

    private static final class Stub implements SourcePlugin {
        public PluginManifest manifest() {
            return null;
        }

        public void start(SourceContext c) {
        }

        public Optional<EntityDocument> fetch(EntityRef ref) {
            return Optional.empty();
        }

        public void close() {
        }

        @Override
        public java.util.Set<String> vectorColumns(String kind) {
            return java.util.Set.of("pnl");
        }

        @Override
        public Optional<ColumnSet> columns(String kind, Collection<String> paths, AsOf asOf) {
            Map<String, double[]> n = new LinkedHashMap<>();
            Map<String, String[]> t = new LinkedHashMap<>();
            n.put("mtm", new double[] {1.5, Double.NaN, 3});
            t.put("book", new String[] {"a", "b", null});
            return Optional.of(new ColumnSet(new String[] {"t1", "t2", "t3"}, n, t, D).select(paths));
        }

        @Override
        public boolean vectors(String kind, String column, List<String> texts, AsOf asOf, VectorSink sink) {
            sink.row("t3", new double[] {7, 8, 9}, 3, null);          // the source's order differs from the columns' order
            sink.row("t1", new double[] {1, 2, 3}, 3, null);
            sink.row("t2", new double[3], -1, null);
            return true;
        }
    }

    @Test
    void theDefaultViewsEqualTheColumnsAndVectorsInTheColumnsOrder() throws Exception {
        try (BulkRead b = new Stub().bulk(new BulkRequest("trade", AsOf.of(D), List.of("mtm", "book"), List.of("pnl"), null, null)).orElseThrow()) {
            assertThat(b.rows()).isEqualTo(3);
            assertThat(b.id(1)).isEqualTo("t2");
            assertThat(b.columns().numbers("mtm").get(0)).isEqualTo(1.5);
            assertThat(b.columns().isNull("mtm", 1)).isTrue();
            assertThat(b.columns().text("book", 1)).isEqualTo("b");
            assertThat(b.columns().isNull("book", 2)).isTrue();
            DoubleVectors v = b.doubles("pnl");
            assertThat(v.rows()).isEqualTo(3);
            assertThat(v.value(0, 2)).isEqualTo(3d);                  // t1
            assertThat(v.length(1)).isEqualTo(-1);                    // t2: no vector
            assertThat(v.value(2, 0)).isEqualTo(7d);                  // t3
            assertThat(b.floats("pnl")).isNull();
        }
    }

    @Test
    void aVectorOnlyAskTakesTheIdsFromTheVectors() throws Exception {
        try (BulkRead b = new Stub().bulk(new BulkRequest("trade", AsOf.of(D), null, List.of("pnl"), null, null)).orElseThrow()) {
            assertThat(b.rows()).isEqualTo(3);
            assertThat(b.id(0)).isEqualTo("t3");
            assertThat(b.doubles("pnl").value(0, 1)).isEqualTo(8d);
        }
    }

    @Test
    void aColumnTheSourceDoesNotKeepAsAVectorIsRefusedAndCloseIsIdempotent() throws Exception {
        assertThat(new Stub().bulk(new BulkRequest("trade", AsOf.of(D), null, List.of("other"), null, null))).isEmpty();
        int[] n = {0};
        BulkRead r = new BulkRead(new ColumnSet(new String[0], Map.of(), Map.of(), D).view(), Map.of(), null, D, null, null, null, () -> n[0]++);
        r.close();
        r.close();
        assertThat(n[0]).isEqualTo(1);
    }
}
