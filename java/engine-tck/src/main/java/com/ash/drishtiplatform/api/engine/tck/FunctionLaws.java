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
package com.ash.drishtiplatform.api.engine.tck;

import com.ash.drishtiplatform.api.engine.DoubleVectors;
import com.ash.drishtiplatform.api.engine.EngineException;
import com.ash.drishtiplatform.api.engine.FloatVectors;
import com.ash.drishtiplatform.api.engine.Lease;
import com.ash.drishtiplatform.api.engine.RowSet;
import com.ash.drishtiplatform.api.engine.Session;
import com.ash.drishtiplatform.api.engine.VectorViews;
import com.ash.drishtiplatform.api.engine.host.DeclaredFunction;
import com.ash.drishtiplatform.api.engine.host.DeclaredFunctions;
import com.ash.drishtiplatform.api.engine.host.EngineInstance;
import com.ash.drishtiplatform.api.engine.host.EngineJar;
import java.lang.management.ManagementFactory;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.DoubleBuffer;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * The kit's group {@code functions}, the two laws of declared functions (specification 19.7), run on a live session of the engine with the
 * kit's own data: 4,096 rows of 256 doubles (or floats) from {@code SplittableRandom(19)}, Gaussian, and the row sets "whole" and four
 * contiguous runs ("parts").
 *
 * <ul>
 * <li><b>merge law</b> (functions with {@code mergeable = true}): the merge of the four partial results equals the result on the whole,
 *     within {@code 1e-12 * 4 * max(|whole|, max |partial|, 1e-300)} for a {@code double}, the same per element (scaled by the largest
 *     absolute value of the vector) for a {@code double[]}, exactly for an {@code int}, {@code long}, {@code boolean} or {@code String}.</li>
 * <li><b>no copy of the input</b> (functions with a vector parameter): over five calls after three to warm up, the least number of bytes
 *     the JVM allocated during one call is below a quarter of the input's bytes (8 MiB: 2 MiB).</li>
 * </ul>
 *
 * A function with a {@code Columns} or {@code Table} parameter or result, or one that refuses the kit's arguments, is reported as not
 * exercised, in words: never silently.
 */
public final class FunctionLaws {
    static final String GROUP = "functions";
    static final int ROWS = 4096;
    static final int WIDTH = 256;
    static final String MERGE = "merge law";
    static final String COPY = "no copy of the input";

    private FunctionLaws() {
    }

    /** The results of the two laws for every available function of {@code reg}'s declared functions. */
    public static List<Result> check(EngineJar jar, EngineJar.Registered reg, EngineInstance instance, Session session) {
        List<Result> out = new ArrayList<>();
        DeclaredFunctions bound = DeclaredFunctions.bind(jar, reg);
        for (DeclaredFunction f : bound.list()) {
            if (f.state() != DeclaredFunction.State.AVAILABLE) {
                continue;                                   // the group's other rule reports it
            }
            String subject = reg.id() + " " + f.name();
            List<String> types = parameters(f.descriptor());
            String result = result(f.descriptor());
            String unsupported = unsupported(types, result);
            if (unsupported != null) {
                if (f.mergeable()) {
                    out.add(Result.ok(GROUP, subject, MERGE, "not exercised: no kit data for " + unsupported));
                }
                if (hasVectors(types)) {
                    out.add(Result.ok(GROUP, subject, COPY, "not exercised: no kit data for " + unsupported));
                }
                continue;
            }
            Data data = new Data();
            if (f.mergeable()) {
                out.add(merge(bound, instance, session, f, types, result, data, subject));
            }
            if (hasVectors(types)) {
                out.add(copy(bound, instance, session, f, types, data, subject));
            }
        }
        return out;
    }

    // ---- the laws ----------------------------------------------------------------------------------------------------------------

    private static Result merge(DeclaredFunctions bound, EngineInstance instance, Session session, DeclaredFunction f, List<String> types, String result,
            Data data, String subject) {
        if (!types.contains(ROWSET)) {
            return Result.ok(GROUP, subject, MERGE, "not exercised: the function takes no RowSet, so there is nothing to split");
        }
        try {
            Object whole = bound.call(instance, session, f.name(), f.version(), data.args(types, RowSet.all(ROWS)));
            List<Object> partials = new ArrayList<>();
            int run = ROWS / 4;
            for (int p = 0; p < 4; p++) {
                partials.add(bound.call(instance, session, f.name(), f.version(), data.args(types, RowSet.range(p * run, (p + 1) * run))));
            }
            Object merged = bound.merge(instance, session, f.name(), f.version(), partials);
            String diff = differ(f.name(), result, whole, merged, partials);
            return diff == null ? Result.ok(GROUP, subject, MERGE, "the merge of four parts equals the whole")
                    : Result.fail(GROUP, subject, MERGE, diff);
        } catch (EngineException e) {
            return e.kind() == EngineException.Kind.REFUSED
                    ? Result.ok(GROUP, subject, MERGE, "not exercised: refused the kit arguments: " + e.getMessage())
                    : Result.fail(GROUP, subject, MERGE, f.name() + " failed on the kit's data: " + e.getMessage());
        }
    }

    private static Result copy(DeclaredFunctions bound, EngineInstance instance, Session session, DeclaredFunction f, List<String> types, Data data,
            String subject) {
        com.sun.management.ThreadMXBean mx;
        try {
            mx = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        } catch (ClassCastException e) {
            return Result.ok(GROUP, subject, COPY, "not measured: the JVM does not report allocated bytes");
        }
        long input = (long) ROWS * WIDTH * (data.usesFloats(types) ? 4 : 8);
        try {
            RowSet all = types.contains(ROWSET) ? RowSet.all(ROWS) : null;
            for (int i = 0; i < 3; i++) {
                bound.call(instance, session, f.name(), f.version(), data.args(types, all));
            }
            long least = Long.MAX_VALUE;
            for (int i = 0; i < 5; i++) {
                List<Object> args = data.args(types, all);
                long before = mx.getTotalThreadAllocatedBytes();
                bound.call(instance, session, f.name(), f.version(), args);
                long after = mx.getTotalThreadAllocatedBytes();
                if (before < 0 || after < 0) {
                    return Result.ok(GROUP, subject, COPY, "not measured: the JVM does not report allocated bytes");
                }
                least = Math.min(least, after - before);
            }
            return least < input / 4 ? Result.ok(GROUP, subject, COPY, "the call allocates less than a quarter of its input")
                    : Result.fail(GROUP, subject, COPY, f.name() + " allocated " + least + " bytes in one call on an input of " + input
                            + " bytes: it copies its vectors (the limit is " + input / 4 + ")");
        } catch (EngineException e) {
            return e.kind() == EngineException.Kind.REFUSED
                    ? Result.ok(GROUP, subject, COPY, "not exercised: refused the kit arguments: " + e.getMessage())
                    : Result.fail(GROUP, subject, COPY, f.name() + " failed on the kit's data: " + e.getMessage());
        }
    }

    /** Null when the merged result equals the whole within the rule of its type; else the words. */
    private static String differ(String name, String type, Object whole, Object merged, List<Object> partials) {
        if (whole instanceof Double w && merged instanceof Double m) {
            double big = Math.max(Math.abs(w), 1e-300);
            for (Object p : partials) {
                big = Math.max(big, Math.abs((Double) p));
            }
            return Math.abs(m - w) <= 1e-12 * 4 * big ? null : name + ": merge " + m + ", whole " + w + " (limit " + 1e-12 * 4 * big + ")";
        }
        if (whole instanceof double[] w && merged instanceof double[] m) {
            if (w.length != m.length) {
                return name + ": merge has " + m.length + " element(s), whole " + w.length;
            }
            double big = 1e-300;
            for (double x : w) {
                big = Math.max(big, Math.abs(x));
            }
            for (Object p : partials) {
                for (double x : (double[]) p) {
                    big = Math.max(big, Math.abs(x));
                }
            }
            for (int i = 0; i < w.length; i++) {
                if (!(Math.abs(m[i] - w[i]) <= 1e-12 * 4 * big)) {
                    return name + " element " + i + ": merge " + m[i] + ", whole " + w[i] + " (limit " + 1e-12 * 4 * big + ")";
                }
            }
            return null;
        }
        if (whole != null && whole.equals(merged) && (whole instanceof Integer || whole instanceof Long || whole instanceof Boolean || whole instanceof String)) {
            return null;
        }
        return name + ": merge " + show(merged) + ", whole " + show(whole);
    }

    private static String show(Object o) {
        return o instanceof double[] a ? java.util.Arrays.toString(a) : String.valueOf(o);
    }

    // ---- descriptors ---------------------------------------------------------------------------------------------------------------

    private static final String ROWSET = "RowSet";
    private static final String DOUBLES = "DoubleVectors";
    private static final String FLOATS = "FloatVectors";

    /** The parameter types of a method descriptor by simple name ({@code int}, {@code RowSet}, {@code Columns}, ...). */
    static List<String> parameters(String descriptor) {
        List<String> out = new ArrayList<>();
        int i = 1;
        while (descriptor.charAt(i) != ')') {
            i = one(descriptor, i, out);
        }
        return out;
    }

    static String result(String descriptor) {
        List<String> out = new ArrayList<>();
        one(descriptor, descriptor.indexOf(')') + 1, out);
        return out.get(0);
    }

    private static int one(String d, int i, List<String> out) {
        char c = d.charAt(i);
        switch (c) {
            case 'I': out.add("int"); return i + 1;
            case 'J': out.add("long"); return i + 1;
            case 'D': out.add("double"); return i + 1;
            case 'Z': out.add("boolean"); return i + 1;
            case 'V': out.add("void"); return i + 1;
            case '[': {
                List<String> inner = new ArrayList<>();
                int next = one(d, i + 1, inner);
                out.add(inner.get(0) + "[]");
                return next;
            }
            default: {
                int end = d.indexOf(';', i);
                String full = d.substring(i + 1, end);
                out.add(full.substring(full.lastIndexOf('/') + 1));
                return end + 1;
            }
        }
    }

    private static boolean hasVectors(List<String> types) {
        return types.contains(DOUBLES) || types.contains(FLOATS);
    }

    /** The first parameter or result type the kit has no data for, or null. */
    private static String unsupported(List<String> types, String result) {
        for (String t : types) {
            if (!List.of("int", "long", "double", "boolean", "String", ROWSET, DOUBLES, FLOATS).contains(t)) {
                return t;
            }
        }
        return List.of("int", "long", "double", "boolean", "String", "double[]").contains(result) ? null : result;
    }

    // ---- the kit's data ------------------------------------------------------------------------------------------------------------

    /** The vectors, made once per function (8 MiB as doubles, 4 MiB as floats). */
    private static final class Data {
        private DoubleVectors doubles;
        private FloatVectors floats;

        boolean usesFloats(List<String> types) {
            return !types.contains(DOUBLES) && types.contains(FLOATS);
        }

        List<Object> args(List<String> types, RowSet rows) {
            List<Object> out = new ArrayList<>();
            for (String t : types) {
                out.add(switch (t) {
                    case "int" -> 0;
                    case "long" -> 0L;
                    case "double" -> 0.5;
                    case "boolean" -> false;
                    case "String" -> "";
                    case ROWSET -> rows;
                    case DOUBLES -> doubles();
                    default -> floats();
                });
            }
            return out;
        }

        private DoubleVectors doubles() {
            if (doubles == null) {
                DoubleBuffer b = ByteBuffer.allocateDirect(ROWS * WIDTH * 8).order(ByteOrder.nativeOrder()).asDoubleBuffer();
                SplittableRandom r = new SplittableRandom(19L);
                for (int i = 0; i < ROWS * WIDTH; i++) {
                    b.put(i, gauss(r));
                }
                b.clear();
                doubles = VectorViews.doubles(b, WIDTH, Lease.FOREVER);
            }
            return doubles;
        }

        private FloatVectors floats() {
            if (floats == null) {
                FloatBuffer b = ByteBuffer.allocateDirect(ROWS * WIDTH * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
                SplittableRandom r = new SplittableRandom(19L);
                for (int i = 0; i < ROWS * WIDTH; i++) {
                    b.put(i, (float) gauss(r));
                }
                b.clear();
                floats = VectorViews.floats(b, WIDTH, Lease.FOREVER);
            }
            return floats;
        }

        private static double gauss(SplittableRandom r) {
            return Math.sqrt(-2 * Math.log(1 - r.nextDouble())) * Math.cos(2 * Math.PI * r.nextDouble());
        }
    }
}
