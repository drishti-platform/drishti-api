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

import com.ash.drishtiplatform.api.engine.Columns;
import com.ash.drishtiplatform.api.engine.DoubleVectors;
import com.ash.drishtiplatform.api.engine.FloatVectors;
import com.ash.drishtiplatform.api.hot.HotStamp;
import java.time.LocalDate;
import java.util.Map;

/**
 * The answer of {@link SourcePlugin#bulk}: the columns and the vector columns of one date as the engine API's views, valid until
 * {@link #close()} (the close releases the hold of a hot date's mapped file; a heap answer has nothing to release). A reader closes it
 * when its request ends and never keeps a view past that. PREVIEW (0.12.0).
 *
 * @param columns      the requested columns, plus the id column {@code idColumn} (text)
 * @param vectors      vector column to its view: a {@link DoubleVectors} or a {@link FloatVectors} (the held type); row {@code i}
 *                     is the entity of row {@code i} of {@code columns}, a missing vector has length {@code -1}
 * @param idColumn     the name of the text column of {@code columns} that holds the entity ids
 * @param businessDate the date the rows are of, or null
 * @param incomplete   why the rows may be fewer than the date holds, or null
 * @param mixed        columns with values of more than one type, read as objects (heap, small)
 * @param stamp        the truth about a hot answer (as of, built, checked); null for a cold one
 * @param release      what {@link #close()} runs once, or null
 * @param file         the host's file the views are mapped from, held until {@link #close()}; null for a heap answer
 * @param filePaths    every document path {@code file} holds (numbers, texts, vectors), asked for or not: whoever hands the file to
 *                     another process checks access against all of them; empty when there is no file
 */
public record BulkRead(Columns columns, Map<String, Object> vectors, String idColumn, LocalDate businessDate, String incomplete,
        Map<String, Object[]> mixed, HotStamp stamp, Runnable release, java.nio.file.Path file,
        java.util.Set<String> filePaths) implements AutoCloseable {

    /** An answer without a file of its own ({@link #file} null). */
    public BulkRead(Columns columns, Map<String, Object> vectors, String idColumn, LocalDate businessDate, String incomplete,
            Map<String, Object[]> mixed, HotStamp stamp, Runnable release) {
        this(columns, vectors, idColumn, businessDate, incomplete, mixed, stamp, release, null, java.util.Set.of());
    }

    /** The column of {@link ColumnSet#view()} that holds the ids. */
    public static final String ID_COLUMN = "$id";

    public BulkRead {
        vectors = vectors == null ? Map.of() : Map.copyOf(vectors);
        mixed = mixed == null ? Map.of() : mixed;
        filePaths = filePaths == null ? java.util.Set.of() : java.util.Set.copyOf(filePaths);
        idColumn = idColumn == null ? ID_COLUMN : idColumn;
        if (release != null) {
            Runnable once = release;
            java.util.concurrent.atomic.AtomicBoolean done = new java.util.concurrent.atomic.AtomicBoolean();
            release = () -> {
                if (done.compareAndSet(false, true)) {
                    once.run();
                }
            };
        }
    }

    /** The vector column as a double view, or null when it is held as floats or is not held. */
    public DoubleVectors doubles(String column) {
        return vectors.get(column) instanceof DoubleVectors d ? d : null;
    }

    /** The vector column as a float view, or null when it is held as doubles or is not held. */
    public FloatVectors floats(String column) {
        return vectors.get(column) instanceof FloatVectors f ? f : null;
    }

    /** Rows of the answer. */
    public int rows() {
        return columns.rows();
    }

    /** The id of row {@code i}. */
    public String id(int i) {
        return columns.text(idColumn, i);
    }

    /** Releases the hold; idempotent. */
    @Override
    public void close() {
        if (release != null) {
            release.run();
        }
    }
}
