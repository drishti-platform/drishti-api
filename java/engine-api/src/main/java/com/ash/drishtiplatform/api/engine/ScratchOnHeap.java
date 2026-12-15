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

import java.nio.DoubleBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** The heap scratch rows ({@link Scratch#onHeap}). */
final class ScratchOnHeap implements Scratch {
    private final int width;
    private final int perChunk;
    private final List<double[]> chunks = new ArrayList<>();
    private final AtomicBoolean closed = new AtomicBoolean();
    private int rows;
    private boolean finished;

    ScratchOnHeap(int width) {
        if (width <= 0) {
            throw new IllegalArgumentException("a scratch row has at least one value");
        }
        this.width = width;
        this.perChunk = Math.max(1, Math.min(65_536, (1 << 25) / width));   // one chunk under 256 MB
    }

    @Override
    public int width() {
        return width;
    }

    @Override
    public int rows() {
        return rows;
    }

    @Override
    public long bytes() {
        return 8L * rows * width;
    }

    @Override
    public synchronized int add(double[] values, int length) {
        if (finished || closed.get()) {
            throw new IllegalStateException("the scratch rows are " + (closed.get() ? "closed" : "finished"));
        }
        int c = rows / perChunk;
        if (c == chunks.size()) {
            chunks.add(new double[perChunk * width]);
        }
        double[] chunk = chunks.get(c);
        int off = rows % perChunk * width;
        int n = Math.max(0, Math.min(length, width));
        System.arraycopy(values, 0, chunk, off, n);
        for (int j = n; j < width; j++) {
            chunk[off + j] = Double.NaN;
        }
        return rows++;
    }

    @Override
    public synchronized DoubleVectors finish() {
        if (finished) {
            throw new IllegalStateException("the scratch rows are finished already");
        }
        finished = true;
        List<DoubleBuffer> pieces = new ArrayList<>();
        for (int c = 0; c < chunks.size(); c++) {
            int n = Math.min(perChunk, rows - c * perChunk);
            pieces.add(DoubleBuffer.wrap(chunks.get(c), 0, n * width).slice());
        }
        return VectorViews.doubles(pieces, width, null, new Lease() {
            @Override
            public String version() {
                return "";
            }

            @Override
            public boolean open() {
                return !closed.get();
            }
        });
    }

    @Override
    public synchronized void close() {
        if (closed.compareAndSet(false, true)) {
            chunks.clear();
        }
    }
}
