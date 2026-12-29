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

import java.nio.IntBuffer;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * API 0.1.7: a host-owned file a pack function may read in place, without a copy (specification 5.4). Two kinds: an Arrow IPC file
 * ({@link Kind#ARROW_FILE}, uncompressed, little-endian) and a raw row-major FLOAT64 matrix ({@link Kind#MATRIX_FLOAT64}: {@code rows}
 * rows of {@code width} doubles from byte {@code offset}). A lease may name a row range ({@link #rows}) or an ascending row index
 * ({@link #select}); both are copies of this record with the one member changed. The path is absolute; the host checks the file's identity
 * before it hands the lease on, and the worker checks it again as it opens the file.
 *
 * <p>API 0.1.12: a host that answers {@link InputTable#mapped} also says which field of the file holds each contract column
 * ({@link #fields}), and may hold the file for the reader ({@link #release}, run by {@link #close}). {@link Kind#MATRIX_FLOAT32} is the
 * matrix of a store that holds floats.
 *
 * @param kind which file layout
 * @param file the absolute path of the host's file
 * @param offset the matrix kind: byte offset of its first value; 0 otherwise
 * @param rows the matrix kind: rows; 0 otherwise
 * @param width the matrix kind: values a row; 0 otherwise
 * @param from first row of the range, -1 for the whole file
 * @param to end (exclusive) of the range
 * @param index ascending row numbers to read (null: every row of the range)
 * @param fields contract column to the file's field name, in the column order (empty: the file's own names are the columns)
 * @param constants contract column to the one value every row has in it, for a column the host supplies and the file does not hold (the
 *        business date of a one-date file); such a column's entry in {@code fields} is {@code c:<path>}
 * @param more the further files of an input that spans several (one a business date), in row order after this one, each with its own
 *        fields and constants; this input's {@link #release} lets go of all of them
 * @param release lets go of the host's hold on the file (null: there is none); run once by {@link #close}
 */
public record MappedInput(Kind kind, Path file, long offset, int rows, int width, long from, long to, IntBuffer index,
        Map<String, String> fields, Map<String, String> constants, java.util.List<MappedInput> more, Runnable release) implements AutoCloseable {

    /** The file layouts. */
    public enum Kind { ARROW_FILE, MATRIX_FLOAT64, MATRIX_FLOAT32 }

    public MappedInput {
        if (kind == null || file == null) {
            throw new IllegalArgumentException("a mapped input needs a kind and a file");
        }
        if (!file.isAbsolute()) {
            throw new IllegalArgumentException("a mapped input names an absolute path, not " + file);
        }
        if (offset < 0 || rows < 0 || width < 0) {
            throw new IllegalArgumentException("a mapped input's offset, rows and width must not be negative");
        }
        if (kind != Kind.ARROW_FILE && width < 1) {
            throw new IllegalArgumentException("a matrix input needs a width of at least 1");
        }
        if (from != -1 && (from < 0 || to < from)) {
            throw new IllegalArgumentException("the row range " + from + ".." + to + " is not valid");
        }
        if (kind != Kind.ARROW_FILE && from != -1 && to > rows) {
            throw new IllegalArgumentException("the row range " + from + ".." + to + " passes the " + rows + " rows of the matrix");
        }
        if (index != null) {
            IntBuffer ix = index.asReadOnlyBuffer();
            int last = -1;
            while (ix.hasRemaining()) {
                int v = ix.get();
                if (v <= last) {
                    throw new IllegalArgumentException("a row index must be ascending and without repeats (" + v + " follows " + last + ")");
                }
                if (kind != Kind.ARROW_FILE && v >= rows) {
                    throw new IllegalArgumentException("row " + v + " of the index passes the " + rows + " rows of the matrix");
                }
                last = v;
            }
            index = index.asReadOnlyBuffer();
        }
        fields = fields == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(fields));
        constants = constants == null ? Map.of() : Map.copyOf(constants);
        more = more == null ? java.util.List.of() : java.util.List.copyOf(more);
        for (MappedInput m : more) {
            if (kind != Kind.ARROW_FILE || m.kind != Kind.ARROW_FILE || !m.more.isEmpty()) {
                throw new IllegalArgumentException("an input of several files is of Arrow files, listed once");
            }
        }
        if (release != null) {
            Runnable once = release;
            AtomicBoolean done = new AtomicBoolean();
            release = () -> {
                if (done.compareAndSet(false, true)) {
                    once.run();
                }
            };
        }
    }

    /** A file without a column map and without a hold (API 0.1.7). */
    public MappedInput(Kind kind, Path file, long offset, int rows, int width, long from, long to, IntBuffer index) {
        this(kind, file, offset, rows, width, from, to, index, Map.of(), Map.of(), java.util.List.of(), null);
    }

    /** An Arrow IPC file the host holds, its fields under the contract's column names ({@code fields}); {@code release} lets go. */
    public static MappedInput held(Path file, Map<String, String> fields, Runnable release) {
        return held(file, fields, Map.of(), release);
    }

    /** {@link #held(Path, Map, Runnable)} with columns the host supplies as one value each ({@code constants}). */
    public static MappedInput held(Path file, Map<String, String> fields, Map<String, String> constants, Runnable release) {
        return new MappedInput(Kind.ARROW_FILE, file, 0, 0, 0, -1, -1, null, fields, constants, java.util.List.of(), release);
    }

    /** One input of several files, in row order: closing it closes each of them. */
    public static MappedInput several(java.util.List<MappedInput> files) {
        java.util.List<MappedInput> all = java.util.List.copyOf(files);
        MappedInput head = all.get(0);
        return new MappedInput(head.kind, head.file, head.offset, head.rows, head.width, head.from, head.to, head.index, head.fields, head.constants,
                all.subList(1, all.size()), () -> closeAll(all));
    }

    /** Closes each input, also after one of them fails to; then the first failure is rethrown, the later ones suppressed under it. */
    public static void closeAll(java.util.List<MappedInput> inputs) {
        Throwable first = null;
        for (MappedInput input : inputs) {
            try {
                input.close();
            } catch (RuntimeException | Error e) {
                if (first == null) {
                    first = e;
                } else if (first != e) {
                    first.addSuppressed(e);
                }
            }
        }
        if (first instanceof RuntimeException e) {
            throw e;
        }
        if (first instanceof Error e) {
            throw e;
        }
    }

    /** Lets go of the host's hold on the file; idempotent, and nothing without one. */
    @Override
    public void close() {
        if (release != null) {
            release.run();
        }
    }

    /** An Arrow IPC file, whole. */
    public static MappedInput arrowFile(Path file) {
        return new MappedInput(Kind.ARROW_FILE, file, 0, 0, 0, -1, -1, null);
    }

    /** A FLOAT64 matrix file: {@code rows} rows of {@code width} doubles from byte {@code offset}. */
    public static MappedInput matrix(Path file, long offset, int rows, int width) {
        return new MappedInput(Kind.MATRIX_FLOAT64, file, offset, rows, width, -1, -1, null);
    }

    /** The same file, rows {@code [from, to)} only. */
    public MappedInput rows(long from, long to) {
        return new MappedInput(kind, file, offset, rows, width, from, to, index, fields, constants, more, release);
    }

    /** The same file, only the rows of {@code index} (ascending, each below the matrix's rows). */
    public MappedInput select(IntBuffer index) {
        return new MappedInput(kind, file, offset, rows, width, from, to, index, fields, constants, more, release);
    }
}
