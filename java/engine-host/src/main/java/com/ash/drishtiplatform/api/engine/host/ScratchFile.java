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
package com.ash.drishtiplatform.api.engine.host;

import com.ash.drishtiplatform.api.engine.DoubleVectors;
import com.ash.drishtiplatform.api.engine.EngineException;
import com.ash.drishtiplatform.api.engine.Lease;
import com.ash.drishtiplatform.api.engine.Scratch;
import com.ash.drishtiplatform.api.engine.VectorViews;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.DoubleBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * The scratch rows of one image build ({@link Scratch}) in a file beside the image, {@code <image>.<k>.rows.part}: a name the kept
 * disk's start scan removes after a hard kill. Rows are written through one direct buffer of 4 MB; every 64 MB written the host's
 * {@link KeptImages.Room} is asked whether the disk can hold the build ({@code ENG-5003} when it cannot). {@link #finish()} maps the
 * file, a run of whole rows per piece, through the host's mapper, as one view; {@link #close()} releases the regions and deletes the file.
 */
final class ScratchFile implements Scratch {

    private static final int BUFFER = 4 << 20;
    private static final long CHECK_EVERY = 64L << 20;

    private final Path file;
    private final int width;
    private final KeptImages.Mapper mapper;
    private final KeptImages.Room room;
    private final long pieceBytes;
    private final AtomicLong live;
    private final AtomicBoolean closed = new AtomicBoolean();
    private final List<KeptImages.Region> regions = new ArrayList<>();
    private final ByteBuffer bytes;
    private final DoubleBuffer doubles;
    private FileChannel ch;
    private int rows;
    private long written;
    private long checked;
    private boolean finished;

    ScratchFile(Path file, int width, KeptImages.Mapper mapper, KeptImages.Room room, long pieceBytes, AtomicLong live) throws EngineException {
        if (width <= 0) {
            throw new IllegalArgumentException("a scratch row has at least one value");
        }
        this.file = file;
        this.width = width;
        this.mapper = mapper;
        this.room = room;
        this.pieceBytes = pieceBytes;
        this.live = live;
        this.bytes = ByteBuffer.allocateDirect((int) Math.max(BUFFER, 8L * width)).order(ByteOrder.LITTLE_ENDIAN);
        this.doubles = bytes.asDoubleBuffer();
        try {
            Files.createDirectories(file.getParent());
            this.ch = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.READ,
                    StandardOpenOption.WRITE);
        } catch (IOException e) {
            throw unavailable(e);
        }
    }

    @Override
    public int width() {
        return width;
    }

    @Override
    public synchronized int rows() {
        return rows;
    }

    @Override
    public synchronized long bytes() {
        return 8L * rows * width;
    }

    @Override
    public synchronized int add(double[] values, int length) throws EngineException {
        if (finished || closed.get()) {
            throw new IllegalStateException("the scratch rows are " + (closed.get() ? "closed" : "finished"));
        }
        if (doubles.remaining() < width) {
            flush();
        }
        int n = Math.max(0, Math.min(length, width));
        doubles.put(values, 0, n);
        for (int j = n; j < width; j++) {
            doubles.put(Double.NaN);
        }
        return rows++;
    }

    /** Writes the buffered rows; asks the room at each 64 MB. */
    private void flush() throws EngineException {
        int n = doubles.position() * Double.BYTES;
        if (n == 0) {
            return;
        }
        bytes.clear().limit(n);
        try {
            long at = written;
            while (bytes.hasRemaining()) {
                at += ch.write(bytes, at);
            }
            written = at;
        } catch (IOException e) {
            throw unavailable(e);
        }
        live.addAndGet(n);
        bytes.clear();
        doubles.clear();
        if (written - checked >= CHECK_EVERY) {
            checked = written;
            room.check(file.getParent(), written);
        }
    }

    @Override
    public synchronized DoubleVectors finish() throws EngineException {
        if (closed.get()) {
            throw new IllegalStateException("the scratch rows are closed");
        }
        if (finished) {
            throw new IllegalStateException("the scratch rows are finished already");
        }
        flush();
        finished = true;
        long rowBytes = 8L * width;
        long perPiece = Math.max(1, Math.min(pieceBytes, Integer.MAX_VALUE) / rowBytes);
        List<DoubleBuffer> pieces = new ArrayList<>();
        try {
            for (long r = 0; r < rows; r += perPiece) {
                long n = Math.min(perPiece, rows - r);
                KeptImages.Region region = mapper.map(ch, r * rowBytes, n * rowBytes);
                regions.add(region);
                pieces.add(region.buffer().order(ByteOrder.LITTLE_ENDIAN).asDoubleBuffer());
            }
        } catch (IOException e) {
            throw unavailable(e);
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
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        regions.forEach(r -> r.release().run());
        regions.clear();
        try {
            ch.close();
        } catch (IOException e) {
            // the file goes next
        }
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            // the kept disk's start scan removes a .part file left behind
        }
        live.addAndGet(-written);
    }

    private EngineException unavailable(IOException e) {
        return new EngineException("ENG-2010", EngineException.Kind.UNAVAILABLE, "the scratch rows of a kept image cannot be written: " + e.getMessage(),
                Map.of(), e);
    }
}
