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

import com.ash.drishtiplatform.api.engine.Columns;
import com.ash.drishtiplatform.api.engine.Control;
import com.ash.drishtiplatform.api.engine.DoubleVectors;
import com.ash.drishtiplatform.api.engine.EngineException;
import com.ash.drishtiplatform.api.engine.EngineException.Kind;
import com.ash.drishtiplatform.api.engine.EngineFunction;
import com.ash.drishtiplatform.api.engine.FloatVectors;
import com.ash.drishtiplatform.api.engine.Inputs;
import com.ash.drishtiplatform.api.engine.Lease;
import com.ash.drishtiplatform.api.engine.RowSet;
import com.ash.drishtiplatform.api.engine.Session;
import com.ash.drishtiplatform.api.engine.Snapshot;
import com.ash.drishtiplatform.api.engine.Table;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The declared functions of one engine (specification 19.7): the JAR's index ({@value #INDEX}, written at compile time by the engine-processor)
 * is read without loading a class, then bound against the engine's session class, and called through {@link EngineInstance#request}. A function
 * that cannot be bound is {@code OFF} with its reason; the others are {@code AVAILABLE}. Listing, enabling and mapping are the host's.
 */
public final class DeclaredFunctions {
    /** The index file inside an engine JAR. */
    public static final String INDEX = "META-INF/drishti-engine/functions.idx";
    private static final String HEADER = "# drishti-engine functions 1";

    /** One line of the index: a function (with its description) or a merge. */
    public record Entry(String className, String method, String descriptor, String name, String version, boolean mergeable, String description) {}

    /** What the index says: its functions and merges in file order, and the problems of lines that could not be read. */
    public record Index(List<Entry> functions, List<Entry> merges, List<Problem> problems) {}

    private static final Set<Class<?>> PARAMS = Set.of(RowSet.class, FloatVectors.class, DoubleVectors.class, Columns.class, int.class, long.class,
            double.class, boolean.class, String.class);
    private static final Set<Class<?>> RESULTS = Set.of(int.class, long.class, double.class, boolean.class, String.class, double[].class, Table.class);

    private record Bound(DeclaredFunction info, MethodHandle handle, Method method, MethodHandle merge) {}

    private final String engine;
    private final List<Bound> bound;

    private DeclaredFunctions(String engine, List<Bound> bound) {
        this.engine = engine;
        this.bound = bound;
    }

    /** Reads the index of {@code jar}; no class is loaded. A malformed line is a problem {@code ENG-1019} and is skipped. */
    public static Index read(EngineJar jar) {
        List<Entry> functions = new ArrayList<>();
        List<Entry> merges = new ArrayList<>();
        List<Problem> problems = new ArrayList<>();
        String file = jar.path() == null ? EngineJar.CLASS_PATH : jar.path().getFileName().toString();
        int n = 0;
        for (String line : jar.functionIndex()) {
            n++;
            if (line.isBlank()) {
                continue;
            }
            if (line.startsWith("#")) {
                if (n == 1 && !line.equals(HEADER)) {
                    problems.add(new Problem("ENG-1019", file + ": functions.idx line 1: unknown header \"" + line + "\""));
                }
                continue;
            }
            String[] f = line.split("\t", -1);
            if (f[0].equals("function") && f.length == 8 && (f[6].equals("true") || f[6].equals("false"))) {
                functions.add(new Entry(f[1], f[2], f[3], f[4], f[5], f[6].equals("true"), f[7]));
            } else if (f[0].equals("merge") && f.length == 6) {
                merges.add(new Entry(f[1], f[2], f[3], f[4], f[5], false, ""));
            } else {
                problems.add(new Problem("ENG-1019", file + ": functions.idx line " + n + ": not a function or merge line of format 1"));
            }
        }
        return new Index(List.copyOf(functions), List.copyOf(merges), List.copyOf(problems));
    }

    /**
     * Binds the declared functions of {@code engine}: those of its session class (the declared return type of its
     * {@code session(Snapshot, Inputs, Control)}). Index entries of a class that is no engine's session class are {@code OFF} in the first engine's
     * result.
     */
    public static DeclaredFunctions bind(EngineJar jar, EngineJar.Registered engine) {
        Index idx = read(jar);
        List<Bound> out = new ArrayList<>();
        if (idx.functions().isEmpty()) {
            return new DeclaredFunctions(engine.id(), out);
        }
        Set<String> sessionClasses = new java.util.HashSet<>();
        boolean plain = false;
        String mine = null;
        for (EngineJar.Registered r : jar.engines()) {
            String sc = sessionClassName(r);
            if (sc != null) {
                sessionClasses.add(sc);
            }
            if (r == engine) {
                mine = sc;
                plain = sc == null;
            }
        }
        boolean first = !jar.engines().isEmpty() && jar.engines().get(0) == engine;
        for (Entry e : idx.functions()) {
            if (plain) {
                out.add(off(engine, e, "declare session(...) returning the session class: " + engine.id() + "'s session(...) returns plain Session"));
            } else if (e.className().equals(mine)) {
                out.add(bindOne(jar, engine, e, idx));
            } else if (first && !sessionClasses.contains(e.className())) {
                out.add(off(engine, e, "not the session class of any engine of this JAR"));
            }
        }
        return new DeclaredFunctions(engine.id(), List.copyOf(out));
    }

    /** The session class an engine's covariant {@code session(...)} returns; null when it returns plain {@link Session} or cannot be read. */
    private static String sessionClassName(EngineJar.Registered r) {
        Class<?> t = r.type();
        if (t == null) {
            return null;
        }
        try {
            Class<?> c = t.getMethod("session", Snapshot.class, Inputs.class, Control.class).getReturnType();
            return c == Session.class ? null : c.getName();
        } catch (NoSuchMethodException | LinkageError e) {
            return null;
        }
    }

    private static Bound off(EngineJar.Registered engine, Entry e, String reason) {
        return new Bound(new DeclaredFunction(engine.id(), e.name(), e.version(), e.description(), e.mergeable(), e.className(), e.method(), e.descriptor(),
                DeclaredFunction.State.OFF, "ENG-1019 " + e.name() + " " + e.version() + ": " + reason), null, null, null);
    }

    private static Bound bindOne(EngineJar jar, EngineJar.Registered engine, Entry e, Index idx) {
        Class<?> cls;
        try {
            cls = Class.forName(e.className(), false, jar.classLoader());
        } catch (ClassNotFoundException | LinkageError x) {
            return off(engine, e, e.className() + " cannot be loaded");
        }
        Method m = find(cls, e);
        if (m == null) {
            return off(engine, e, "no public method " + e.method() + e.descriptor() + " in " + e.className() + " (the index and the class differ)");
        }
        if (Modifier.isStatic(m.getModifiers())) {
            return off(engine, e, "the method is static");
        }
        EngineFunction a = m.getAnnotation(EngineFunction.class);
        if (a == null || !a.name().equals(e.name()) || !a.version().equals(e.version()) || a.mergeable() != e.mergeable()
                || !a.description().replaceAll("[\\t\\r\\n]+", " ").strip().equals(e.description())) {
            return off(engine, e, "the method's @EngineFunction differs from the index line (name, version, mergeable or description)");
        }
        for (Class<?> p : m.getParameterTypes()) {
            if (!PARAMS.contains(p)) {
                return off(engine, e, "parameter type " + p.getName() + " is not allowed");
            }
        }
        if (!RESULTS.contains(m.getReturnType())) {
            return off(engine, e, "result type " + m.getReturnType().getName() + " is not allowed");
        }
        MethodHandle merge = null;
        if (e.mergeable()) {
            Entry me = idx.merges().stream().filter(x -> x.className().equals(e.className()) && x.name().equals(e.name()) && x.version().equals(e.version()))
                    .findFirst().orElse(null);
            Method mm = me == null ? null : find(cls, me);
            EngineFunction.Merge ann = mm == null ? null : mm.getAnnotation(EngineFunction.Merge.class);
            if (mm == null || ann == null || !ann.name().equals(e.name()) || !ann.version().equals(e.version()) || mm.getParameterCount() != 1
                    || mm.getParameterTypes()[0] != List.class || mm.getReturnType() != m.getReturnType() || Modifier.isStatic(mm.getModifiers())) {
                return off(engine, e, "mergeable, but no public @EngineFunction.Merge of the same name and version taking one List and returning " + m.getReturnType().getName());
            }
            merge = unreflect(mm);
        }
        MethodHandle h = unreflect(m);
        if (h == null || (e.mergeable() && merge == null)) {
            return off(engine, e, "the method is not accessible");
        }
        return new Bound(new DeclaredFunction(engine.id(), e.name(), e.version(), e.description(), e.mergeable(), e.className(), e.method(), e.descriptor(),
                DeclaredFunction.State.AVAILABLE, null), h, m, merge);
    }

    private static MethodHandle unreflect(Method m) {
        try {
            return MethodHandles.publicLookup().unreflect(m);
        } catch (IllegalAccessException x) {
            return null;
        }
    }

    private static Method find(Class<?> cls, Entry e) {
        for (Method m : cls.getMethods()) {
            if (m.getName().equals(e.method()) && descriptor(m).equals(e.descriptor())) {
                return m;
            }
        }
        return null;
    }

    private static String descriptor(Method m) {
        StringBuilder b = new StringBuilder("(");
        for (Class<?> p : m.getParameterTypes()) {
            b.append(p.descriptorString());
        }
        return b.append(')').append(m.getReturnType().descriptorString()).toString();
    }

    /** The engine's declared functions in index order. */
    public List<DeclaredFunction> list() {
        return bound.stream().map(Bound::info).toList();
    }

    private Bound available(String name, String version) throws EngineException {
        for (Bound b : bound) {
            if (b.info().name().equals(name) && b.info().version().equals(version) && b.info().state() == DeclaredFunction.State.AVAILABLE) {
                return b;
            }
        }
        throw new EngineException("ENG-3006", Kind.REFUSED, engine + " has no available function " + name + " " + version);
    }

    /**
     * Calls a function on {@code session} as one request of {@code instance} (admission, in-flight count, watchdog; a suspended instance is
     * {@code ENG-5023}). Unknown or off: {@code ENG-3006}; a wrong count or type of argument: {@code ENG-3007}; a view whose lease closed:
     * {@code ENG-5024}; any other failure of the method: {@code ENG-9000}.
     */
    public Object call(EngineInstance instance, Session session, String name, String version, List<Object> args) throws EngineException {
        Bound b = available(name, version);
        if (!b.method().getDeclaringClass().isInstance(session)) {
            throw new EngineException("ENG-3006", Kind.REFUSED, engine + " function " + name + " " + version + " belongs to " + b.info().className() + ", not to this session");
        }
        Class<?>[] types = b.method().getParameterTypes();
        if (args.size() != types.length) {
            throw new EngineException("ENG-3007", Kind.REFUSED, name + " takes " + types.length + " argument(s), got " + args.size());
        }
        List<Object> call = new ArrayList<>();
        call.add(session);
        List<Lease> leases = new ArrayList<>();
        for (int i = 0; i < types.length; i++) {
            call.add(convert(name, i, types[i], args.get(i), leases));
        }
        return run(instance, b.handle(), call, leases, name, version);
    }

    /** Merges the partials of a mergeable function through its {@code @EngineFunction.Merge} method, under the same rules as {@link #call}. */
    public Object merge(EngineInstance instance, Session session, String name, String version, List<Object> partials) throws EngineException {
        Bound b = available(name, version);
        if (b.merge() == null) {
            throw new EngineException("ENG-3006", Kind.REFUSED, engine + " function " + name + " " + version + " is not mergeable");
        }
        if (!b.method().getDeclaringClass().isInstance(session)) {
            throw new EngineException("ENG-3006", Kind.REFUSED, engine + " function " + name + " " + version + " belongs to " + b.info().className() + ", not to this session");
        }
        return run(instance, b.merge(), List.of(session, List.copyOf(partials)), List.of(), name, version);
    }

    private static Object convert(String fn, int i, Class<?> type, Object a, List<Lease> leases) throws EngineException {
        String where = fn + " argument " + (i + 1) + " (" + type.getSimpleName() + ")";
        if (a == null) {
            throw new EngineException("ENG-3007", Kind.REFUSED, where + " is null");
        }
        if (type == int.class && (a instanceof Integer || a instanceof Short || a instanceof Byte)) {
            return ((Number) a).intValue();
        }
        if (type == long.class && (a instanceof Integer || a instanceof Long || a instanceof Short || a instanceof Byte)) {
            return ((Number) a).longValue();
        }
        if (type == double.class && a instanceof Number n && !(a instanceof java.math.BigDecimal) && !(a instanceof java.math.BigInteger)) {
            return n.doubleValue();
        }
        if (type == boolean.class && a instanceof Boolean) {
            return a;
        }
        if (type == String.class && a instanceof String) {
            return a;
        }
        if (type == RowSet.class && a instanceof RowSet) {
            return a;
        }
        if (type == DoubleVectors.class && a instanceof DoubleVectors v) {
            v.lease().check();
            leases.add(v.lease());
            return a;
        }
        if (type == FloatVectors.class && a instanceof FloatVectors v) {
            v.lease().check();
            leases.add(v.lease());
            return a;
        }
        if (type == Columns.class && a instanceof Columns c) {
            c.lease().check();
            leases.add(c.lease());
            return a;
        }
        throw new EngineException("ENG-3007", Kind.REFUSED, where + " is a " + a.getClass().getSimpleName() + ", which is not accepted for it");
    }

    private Object run(EngineInstance instance, MethodHandle handle, List<Object> call, List<Lease> leases, String name, String version) throws EngineException {
        try {
            return instance.request(() -> {
                try {
                    return handle.invokeWithArguments(call);
                } catch (EngineException | RuntimeException | Error x) {
                    throw x;
                } catch (Throwable x) {
                    throw new Exception(x);
                }
            });
        } catch (EngineException x) {
            throw x;
        } catch (Exception | Error x) {
            for (Lease l : leases) {
                l.check();                                         // a view whose lease closed during the call: ENG-5024, not a crash
            }
            throw new EngineException("ENG-9000", Kind.FAILED, engine + " function " + name + " " + version + " failed: " + x, Map.of(), x);
        }
    }
}
