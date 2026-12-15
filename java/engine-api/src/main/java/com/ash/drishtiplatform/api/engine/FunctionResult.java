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
package com.ash.drishtiplatform.api.engine;

import java.util.List;
import java.util.Map;

/**
 * What a function answered (specification 19.8, engine API 0.1.6): tables by name, or one value. Close it when done; a mapped answer ({@link #columns}) holds the
 * host's result file until then.
 */
public interface FunctionResult extends AutoCloseable {

    /** The result tables by name; empty for a scalar function. */
    Map<String, Table> tables();

    /** The scalar answer; null for a table function. */
    Object value();

    /**
     * API 0.1.7: the table {@code table} as mapped views over the host's result file, one {@link Columns} per record batch, valid until
     * {@link #close()}; null when this answer holds no mapped result (use {@link #tables()}).
     */
    default List<Columns> columns(String table) {
        return null;
    }

    /** API 0.1.7: the table {@code table} as the next call's mapped input (the result file is the lease); null when this answer is not mapped. */
    default MappedInput input(String table) {
        return null;
    }

    /** Releases what the host holds for this answer. */
    @Override
    default void close() {
    }

    /** A table answer: at least one table. */
    static FunctionResult ofTables(Map<String, Table> t) {
        if (t == null || t.isEmpty()) {
            throw new IllegalArgumentException("a table answer needs at least one table");
        }
        Map<String, Table> copy = Map.copyOf(t);
        return new FunctionResult() {
            @Override
            public Map<String, Table> tables() {
                return copy;
            }

            @Override
            public Object value() {
                return null;
            }
        };
    }

    /** A scalar answer: not null. */
    static FunctionResult ofValue(Object v) {
        if (v == null) {
            throw new IllegalArgumentException("a scalar answer needs a value");
        }
        return new FunctionResult() {
            @Override
            public Map<String, Table> tables() {
                return Map.of();
            }

            @Override
            public Object value() {
                return v;
            }
        };
    }
}
