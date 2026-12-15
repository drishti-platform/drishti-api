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

/**
 * Rows of float64 for one image build only (engine API 0.1.10, {@link ImageWriter#scratch}): the host's memory (a mapped file beside the
 * image on the kept disk, or the heap when the host keeps no files), filled row by row in any order, then read in place. It lets a builder
 * hold its rows before it knows their final order, or write them twice, with a heap that does not grow with rows times values. It is
 * released (and its file deleted) when the builder returns, sealed or failed; a view read after that refuses {@code ENG-5024}.
 */
public interface Scratch extends AutoCloseable {

    /** Every row's length. */
    int width();

    /** The rows added so far. */
    int rows();

    /** The bytes the rows take where the host keeps them. */
    long bytes();

    /**
     * Appends a row ({@code values[0..length)}, the rest of the width NaN: as the engine kits pad a short vector) and returns its ordinal;
     * the bits are kept as given ({@code -0.0}, NaN payloads). {@code ENG-5003} when the host's disk guard refuses more.
     */
    int add(double[] values, int length) throws EngineException;

    /** The rows as one view, read in place (once; {@link #add} after it is an {@link IllegalStateException}); its lease ends at {@link #close}. */
    DoubleVectors finish() throws EngineException;

    /** Releases the rows; a second call does nothing. */
    @Override
    void close();

    /** Scratch rows on the heap ({@link Kept#NONE}, a host without files): chunks of at most 65,536 rows, one more allocated as rows arrive. */
    static Scratch onHeap(int width) {
        return new ScratchOnHeap(width);
    }
}
