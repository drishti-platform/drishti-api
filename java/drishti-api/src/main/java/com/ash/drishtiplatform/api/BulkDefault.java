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

import com.ash.drishtiplatform.api.engine.VectorViews;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** The default of {@link SourcePlugin#bulk}: the answer built from the source's {@code columns} and {@code vectors} (heap views, nothing to release). */
final class BulkDefault {
    private BulkDefault() {
    }

    static Optional<BulkRead> read(SourcePlugin p, BulkRequest r) throws Exception {
        if (r.mappedOnly()) {
            return Optional.empty();                            // the default answer is heap
        }
        for (String v : r.vectorColumns()) {
            if (!p.vectorColumns(r.kind()).contains(v)) {
                return Optional.empty();
            }
        }
        ColumnSet cs = null;
        if (!r.columns().isEmpty()) {
            Optional<ColumnSet> have = p.columns(r.kind(), r.columns(), r.asOf(), r.where());
            if (have.isEmpty()) {
                return Optional.empty();
            }
            cs = have.get();
        }
        Map<String, Object> vectors = new LinkedHashMap<>();
        List<String> ids = null;
        for (String v : r.vectorColumns()) {
            List<String> rowIds = new ArrayList<>();
            List<double[]> got = new ArrayList<>();
            int[] width = {0};
            boolean ok = r.range() == null
                    ? p.vectors(r.kind(), v, List.of(), r.asOf(), (id, values, length, texts) -> add(id, values, length, rowIds, got, width))
                    : p.vectors(r.kind(), v, List.of(), r.asOf(), r.range(), (id, values, length, texts) -> add(id, values, length, rowIds, got, width));
            if (!ok) {
                return Optional.empty();
            }
            if (cs != null) {                                   // rows in the columns' order; an id the columns do not hold is left out
                Map<String, Integer> at = new HashMap<>();
                for (int i = 0; i < cs.ids().length; i++) {
                    at.putIfAbsent(cs.ids()[i], i);
                }
                double[][] aligned = new double[cs.ids().length][];
                for (int i = 0; i < rowIds.size(); i++) {
                    Integer to = at.get(rowIds.get(i));
                    if (to != null) {
                        aligned[to] = got.get(i);
                    }
                }
                vectors.put(v, VectorViews.heap(java.util.Arrays.asList(aligned), width[0]));
                continue;
            }
            if (ids == null) {
                ids = rowIds;
            }
            vectors.put(v, VectorViews.heap(got, width[0]));
        }
        if (cs == null) {
            String[] id = ids == null ? new String[0] : ids.toArray(new String[0]);
            cs = new ColumnSet(id, Map.of(), Map.of(), r.asOf() == null ? null : r.asOf().businessDate());
        }
        return Optional.of(new BulkRead(cs.view(), vectors, BulkRead.ID_COLUMN, cs.businessDate(), cs.incomplete(), cs.mixed(), null, null));
    }

    private static void add(String id, double[] values, int length, List<String> ids, List<double[]> rows, int[] width) {
        ids.add(id);
        rows.add(length < 0 ? null : java.util.Arrays.copyOf(values, length));
        width[0] = Math.max(width[0], length);
    }
}
