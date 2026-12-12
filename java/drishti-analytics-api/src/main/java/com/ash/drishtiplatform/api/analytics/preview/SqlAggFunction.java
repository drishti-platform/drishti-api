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
package com.ash.drishtiplatform.api.analytics.preview;

import com.ash.drishtiplatform.api.analytics.AggFunction;
import com.ash.drishtiplatform.api.analytics.Kind;
import java.util.List;

/**
 * An {@link AggFunction} that a SQL engine can also compute (preview: a DuckDB dialect is not promised for ever). The function says how the
 * engine makes its state ({@link #sqlState}, {@link #fromSql}): the tabular provider then computes the states of every cell and total in
 * one {@code GROUP BY GROUPING SETS} query, and the core merges and finishes them exactly as it would the states {@link #add} made. A
 * holistic function's SQL form is its final figure for that grouping set, computed by the engine from the set's own rows (never a merge of
 * other sets). A function that does not implement this interface has no SQL form; callers check {@code instanceof SqlAggFunction}.
 *
 * @param <S> the state
 */
public interface SqlAggFunction<S> extends AggFunction<S> {

    /**
     * The SQL aggregate expressions whose values make the state for one grouping set ({@code inputs}: the quoted input expressions);
     * empty when the function cannot be computed in SQL.
     */
    List<String> sqlState(List<String> inputs);

    /** The state from the values of {@link #sqlState}'s expressions, in order. */
    S fromSql(Object[] parts);

    /** True when the state made by {@link #fromSql} may be merged with another (false for a holistic function's final figure). */
    default boolean sqlStateMergeable() {
        return kind() != Kind.HOLISTIC;
    }
}
