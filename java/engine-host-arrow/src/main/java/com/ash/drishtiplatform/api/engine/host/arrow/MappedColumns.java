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
package com.ash.drishtiplatform.api.engine.host.arrow;

import com.ash.drishtiplatform.api.engine.ColumnSchema.Carrier;
import com.ash.drishtiplatform.api.engine.Columns;
import com.ash.drishtiplatform.api.engine.Lease;
import com.ash.drishtiplatform.math.arrow.MappedArrowFile;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.DoubleBuffer;
import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@link Columns} over one record batch of a mapped Arrow IPC file (engine API 0.1.7), read in place: numbers and integers as buffers of
 * the map, texts and dates a cell at a time, a fixed-size list as slices of its one contiguous buffer. Nothing is copied but a cell's
 * string. Every accessor checks the engine {@link Lease} first and refuses after it ended ({@code ENG-5024}). A column with nulls is refused by
 * {@link #numbers} and {@link #integers} (a slice cannot hold NaN without a copy): read {@link #validity}.
 *
 * <p>Carriers: float64 NUMBER, int64 INTEGER, bool FLAG, utf8 / dict_utf8 / date32 (ISO date) / timestamp (ISO-8601 {@code Z}) /
 * decimal128 (plain string) TEXT, list_float64 LIST.
 */
public final class MappedColumns implements Columns {

    private final MappedArrowFile file;
    private final int batch;
    private final Lease lease;
    private final Map<String, MappedArrowFile.Field> fields = new LinkedHashMap<>();
    private final Map<String, List<String>> dictionaries = new java.util.HashMap<>();

    private MappedColumns(MappedArrowFile file, int batch, Lease lease) {
        this.file = file;
        this.batch = batch;
        this.lease = lease;
        for (MappedArrowFile.Field f : file.fields()) {
            fields.put(f.name(), f);
        }
    }

    /** One {@code Columns} per record batch of the file; all of them read under {@code lease}. */
    public static List<Columns> of(MappedArrowFile file, Lease lease) {
        List<Columns> out = new ArrayList<>(file.batches());
        for (int b = 0; b < file.batches(); b++) {
            out.add(new MappedColumns(file, b, lease));
        }
        return out;
    }

    private void open() {
        if (!lease.open()) {
            throw new IllegalStateException("ENG-5024 the data of version " + lease.version() + " was unloaded while this answer was computed; ask again");
        }
    }

    private MappedArrowFile.Field field(String column) {
        MappedArrowFile.Field f = fields.get(column);
        if (f == null) {
            throw new IllegalArgumentException("the mapped table has no column " + column + " (columns: " + fields.keySet() + ")");
        }
        return f;
    }

    private static Carrier carrierOf(MappedArrowFile.Field f) {
        String t = f.type();
        return switch (t) {
            case "int64" -> Carrier.INTEGER;
            case "float64" -> Carrier.NUMBER;
            case "bool" -> Carrier.FLAG;
            case "utf8", "dict_utf8", "date32", "timestamp_us_utc" -> Carrier.TEXT;
            default -> t.startsWith("decimal128") ? Carrier.TEXT : Carrier.LIST;
        };
    }

    private MappedArrowFile.Field read(String column, Carrier want) {
        open();
        MappedArrowFile.Field f = field(column);
        if (carrierOf(f) != want) {
            throw new IllegalArgumentException(column + " is of type " + f.type() + ", not read as " + want.name().toLowerCase());
        }
        return f;
    }

    @Override public int rows() { return file.batchRows(batch); }

    @Override public List<String> names() { return List.copyOf(fields.keySet()); }

    @Override public Lease lease() { return lease; }

    @Override public Carrier carrier(String column) {
        return carrierOf(field(column));
    }

    private void noNulls(String column) {
        if (file.nullCount(batch, column) > 0) {
            throw new IllegalArgumentException("column " + column + " has nulls; read validity()");
        }
    }

    @Override public DoubleBuffer numbers(String column) {
        read(column, Carrier.NUMBER);
        noNulls(column);
        return file.data(batch, column).asDoubleBuffer();
    }

    @Override public LongBuffer integers(String column) {
        read(column, Carrier.INTEGER);
        noNulls(column);
        return file.data(batch, column).asLongBuffer();
    }

    @Override public boolean isNull(String column, int row) {
        open();
        field(column);
        ByteBuffer v = file.validity(batch, column);
        return v != null && (v.get(row >> 3) & (1 << (row & 7))) == 0;
    }

    @Override public ByteBuffer validity(String column) {
        open();
        field(column);
        return file.validity(batch, column);
    }

    @Override public boolean flag(String column, int row) {
        read(column, Carrier.FLAG);
        return !isNull(column, row) && (file.data(batch, column).get(row >> 3) & (1 << (row & 7))) != 0;
    }

    @Override public String text(String column, int row) {
        MappedArrowFile.Field f = read(column, Carrier.TEXT);
        if (isNull(column, row)) {
            return null;
        }
        return switch (f.type()) {
            case "utf8" -> utf8(file.offsets(batch, column), file.data(batch, column), row);
            case "dict_utf8" -> dictionary(column).get(file.data(batch, column).asIntBuffer().get(row));
            case "date32" -> LocalDate.ofEpochDay(file.data(batch, column).asIntBuffer().get(row)).toString();
            case "timestamp_us_utc" -> {
                long us = file.data(batch, column).asLongBuffer().get(row);
                yield Instant.ofEpochSecond(Math.floorDiv(us, 1_000_000L), Math.floorMod(us, 1_000_000L) * 1000L).toString();
            }
            default -> decimal(file.data(batch, column), row, f.scale()).toPlainString();
        };
    }

    private static String utf8(ByteBuffer offsets, ByteBuffer data, int row) {
        int from = offsets.getInt(row * 4);
        int to = offsets.getInt(row * 4 + 4);
        byte[] b = new byte[to - from];
        data.duplicate().position(from).get(b);
        return new String(b, StandardCharsets.UTF_8);
    }

    private static BigDecimal decimal(ByteBuffer data, int row, int scale) {
        byte[] be = new byte[16];
        for (int i = 0; i < 16; i++) {
            be[15 - i] = data.get(row * 16 + i);          // little-endian two's complement to the big-endian BigInteger takes
        }
        return new BigDecimal(new BigInteger(be), scale);
    }

    @Override public DoubleBuffer list(String column, int row) {
        MappedArrowFile.Field f = read(column, Carrier.LIST);
        if (isNull(column, row)) {
            return null;
        }
        DoubleBuffer all = file.child(batch, column).asDoubleBuffer();
        int w = f.width();
        return all.slice(row * w, w).asReadOnlyBuffer();
    }

    @Override public DoubleBuffer listValues(String column) {
        read(column, Carrier.LIST);
        return file.child(batch, column).asDoubleBuffer();
    }

    @Override public IntBuffer codes(String column) {
        open();
        MappedArrowFile.Field f = field(column);
        if (!"dict_utf8".equals(f.type()) || file.nullCount(batch, column) > 0) {
            return null;                                   // with nulls the codes under them are undefined: read text()
        }
        return file.data(batch, column).asIntBuffer();
    }

    @Override public List<String> dictionary(String column) {
        open();
        MappedArrowFile.Field f = field(column);
        if (!"dict_utf8".equals(f.type())) {
            return null;
        }
        synchronized (dictionaries) {
            return dictionaries.computeIfAbsent(column, c -> {
                ByteBuffer off = file.dictionaryOffsets(c);
                ByteBuffer data = file.dictionaryValues(c);
                List<String> out = new ArrayList<>(file.dictionarySize(c));
                for (int i = 0; i < file.dictionarySize(c); i++) {
                    out.add(utf8(off, data, i));
                }
                return List.copyOf(out);
            });
        }
    }
}
