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
package com.ash.drishtiplatform.api.analytics;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * A model query (ARCHITECTURE.md §28 › Rūpaka: the original design and every phase as built, section 7): fields to group by, measures to compute, filters, business dates and a sort. It names things of the
 * dataset only; the compiler checks every name against the model and binds every value as a parameter. This record is the public JSON shape of a model
 * query, frozen word for word at 1.0 (the JSON is read into it by the host, which owns the JSON library).
 *
 * <pre>
 * { "fields": ["trades.desk", "trades.tradeDate.month"], "measures": ["Notional", "MTM"],
 *   "filters": [{"field": "trades.currency", "op": "in", "values": ["USD", "EUR"]}],
 *   "dates": {"from": "2026-10-01", "to": "2026-10-09"}, "orderBy": [{"by": "MTM", "desc": true}], "limit": 100, "layer": "auto" }
 * </pre>
 *
 * @param dates {@code from} and {@code to} (inclusive), or null for the latest business date
 * @param layer {@code auto} (the planner picks rollup, columns or the source), or force {@code columns} / {@code rollup} / {@code direct}
 * @param limit rows wanted, or null for the server's maximum
 * @param detail one row per row of the base (fact) table, duplicates kept (a model query's {@code shape: rows}, ARCHITECTURE.md §28 5.1); false: a query
 *        with fields and no measures answers each distinct combination once
 */
public record ModelQuery(List<String> fields, List<String> measures, List<Filter> filters, LocalDate from, LocalDate to, List<Sort> orderBy,
        Integer limit, String layer, boolean detail) {

    /** A query that groups (no measures: each distinct combination of the fields once). */
    public ModelQuery(List<String> fields, List<String> measures, List<Filter> filters, LocalDate from, LocalDate to, List<Sort> orderBy, Integer limit,
            String layer) {
        this(fields, measures, filters, from, to, orderBy, limit, layer, false);
    }

    /** The comparisons a filter may make. */
    public static final Set<String> OPS = Set.of("eq", "ne", "in", "not-in", "lt", "le", "gt", "ge", "between", "contains", "starts-with", "has", "any-of", "all-of", "is-null", "not-null");

    public record Filter(String field, String op, List<Object> values) {}

    public record Sort(String by, boolean desc) {}

    public ModelQuery {
        fields = List.copyOf(fields);
        measures = List.copyOf(measures);
        filters = List.copyOf(filters);
        orderBy = List.copyOf(orderBy);
        layer = layer == null || layer.isBlank() ? "auto" : layer;
    }
}
