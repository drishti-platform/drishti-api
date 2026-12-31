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
package com.ash.drishtiplatform.api.kernel.preview;

import com.ash.drishtiplatform.api.kernel.security.Principal;
import java.io.IOException;
import java.util.BitSet;
import java.util.List;
import java.util.Map;

/**
 * PREVIEW (outside the API 1.0 promise). A source of desktop data: columns a person may analyse in their own browser, sent by the kernel
 * as one Arrow stream per grant (docs: browser analytics, "the grant"). A module registers one as a bean or a service entry; the kernel
 * applies the site's three locks (the switch, the steward's list of kinds, a contract's {@code desktop: never}), the masks, the caps and the
 * audit line around it. A source reads as the person, through its own person-aware read: the kernel never reads data for it.
 *
 * <p>A source reports every column honestly: a column masked for the viewer says {@link Column#masked()} (the kernel refuses the grant by its
 * name; it never sends a masked or empty column), a column that must never leave the server says {@link Column#never()}.
 */
public interface DesktopSource {

    /** The most rows in one batch the kernel takes. */
    int MAX_BATCH_ROWS = 65_536;

    /** The source's id, the name a page asks for ({@code var.scenario-pnl}); {@code kind:} ids are the kernel's own. */
    String id();

    /** What the person sees in the list. */
    String title();

    /** Every stored kind the source reads: each must pass the site's locks, or the grant is refused. */
    List<String> kinds();

    /**
     * The stored kinds whose columns the source sends beside its own (a trade's book and desk next to its P&amp;L vector): the kernel applies
     * their contracts' {@code desktop: never} (the whole kind or a column), the person's masks, their opening and internal-only marks to the
     * source as to {@link #kinds()}, and refuses a person with a row rule on one of them (the limited view's words). Empty by default.
     */
    default List<String> attributeKinds() {
        return List.of();
    }

    /** The columns as this person may see them (masked ones included, marked). */
    List<Column> columns(Principal viewer);

    /**
     * How many rows {@code ask} holds for this person: counts only, no rows read out. A source counts no further than {@code atMost + 1}
     * (the kernel refuses anything past {@code atMost}), so an estimate never reads more than a grant could hold.
     */
    Estimate estimate(Principal viewer, Ask ask, long atMost);

    /**
     * Writes the rows of {@code ask}, as the person (row rules applied here, on the whole record as the kernel's own reads apply them), in
     * batches of at most {@link #MAX_BATCH_ROWS} rows and about 32 MB each (a wide vector column sends fewer rows a batch: the heap holds one
     * batch), the columns in the order of {@link Ask#columns()}. Stops at once when {@link Sink#batch} answers false (a cap was passed).
     * The kernel cannot check that a source applies row rules, so for now it never asks a module's source for a person limited on one of its
     * kinds (a row rule, a limited role or node grants): such a person is refused before this is called.
     *
     * @return the business date and the data version the rows were read at, resolved <em>before</em> the first batch
     */
    Written write(Principal viewer, Ask ask, Sink sink) throws IOException;

    /**
     * What a write read.
     *
     * @param asOf        the business date read ({@code 2026-12-29}, or {@code current} for an undated kind)
     * @param dataVersion the data's version, or empty
     */
    record Written(String asOf, String dataVersion) {
        public Written {
            asOf = asOf == null ? "current" : asOf;
            dataVersion = dataVersion == null ? "" : dataVersion;
        }
    }

    /**
     * What a page asks for.
     *
     * @param source  the source's id
     * @param scope   what part of the source (its own keys: a filter, a portfolio, a level); never code
     * @param columns the columns by name, in the order they are sent
     * @param asOf    the business date ({@code 2026-12-29}), or null for the latest
     */
    record Ask(String source, Map<String, Object> scope, List<String> columns, String asOf) {
        public Ask {
            scope = scope == null ? Map.of() : Map.copyOf(scope);
            columns = columns == null ? List.of() : List.copyOf(columns);
        }
    }

    /** The wire types of a desktop column. */
    enum Type {
        /** 64-bit floats. */
        FLOAT64,
        /** 64-bit integers. */
        INT64,
        /** True or false. */
        BOOLEAN,
        /** Text, sent as a dictionary (32-bit codes and the distinct values). */
        TEXT,
        /** A fixed-width vector of 64-bit floats a row ({@link Column#width()}): scenario P&amp;L. */
        FLOAT64_VECTOR
    }

    /**
     * A column of the source.
     *
     * @param name   its name
     * @param type   its wire type
     * @param unit   what its values are ({@code money}, {@code rate}, {@code pct}, {@code currency}), or empty
     * @param masked masked for this viewer (for all rows or for some): asking for it refuses the grant
     * @param never  its contract says {@code desktop: never}: it never leaves the server
     * @param width  the vector width of a {@link Type#FLOAT64_VECTOR} column, else 0
     * @param rowKey the row key: a text key may hold more distinct values than a dimension may
     */
    record Column(String name, Type type, String unit, boolean masked, boolean never, int width, boolean rowKey) {
        public Column {
            unit = unit == null ? "" : unit;
        }

        /** A plain column: not masked, not never, no vector, not the key. */
        public static Column of(String name, Type type, String unit) {
            return new Column(name, type, unit, false, false, 0, false);
        }
    }

    /**
     * An estimate.
     *
     * @param rows        the rows the ask holds for this person
     * @param asOf        the business date it would read
     * @param dataVersion the data's version (a page marks its results stale when it changes), or empty
     */
    record Estimate(long rows, String asOf, String dataVersion) {}

    /** Where a source writes its rows: batches of at most {@link #MAX_BATCH_ROWS} rows and about 32 MB (heap; the minimal-heap rule). */
    interface Sink {

        /** One batch; false: stop now (the kernel refuses the grant in words and sends nothing). */
        boolean batch(Batch batch) throws IOException;
    }

    /**
     * One batch of rows: one {@link Values} per asked column, in the ask's order, each holding {@code rows} values.
     *
     * @param rows    how many rows (1 to {@link #MAX_BATCH_ROWS})
     * @param columns the columns' values
     */
    record Batch(int rows, List<Values> columns) {
        public Batch {
            columns = List.copyOf(columns);
        }
    }

    /** One column's values in a batch, typed; {@code nulls} marks the rows without a value (null for none). */
    sealed interface Values {
        /** 64-bit floats. */
        record Float64(double[] values, BitSet nulls) implements Values {}

        /** 64-bit integers. */
        record Int64(long[] values, BitSet nulls) implements Values {}

        /** Booleans. */
        record Bool(boolean[] values, BitSet nulls) implements Values {}

        /** Text; a null entry is a row without a value. */
        record Text(String[] values) implements Values {}

        /** {@code width} floats a row, row after row ({@code values.length == rows * width}). */
        record Float64Vector(int width, double[] values, BitSet nulls) implements Values {}
    }
}
