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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ash.drishtiplatform.api.engine.DoubleVectors;
import com.ash.drishtiplatform.api.engine.Engine;
import com.ash.drishtiplatform.api.engine.EngineException;
import com.ash.drishtiplatform.api.engine.Lease;
import com.ash.drishtiplatform.api.engine.RowSet;
import com.ash.drishtiplatform.api.engine.Session;
import com.ash.drishtiplatform.api.engine.Snapshot;
import com.ash.drishtiplatform.api.engine.VectorViews;
import com.ash.drishtiplatform.api.engine.processor.FunctionIndexProcessor;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.DoubleBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.IntSupplier;
import java.util.function.UnaryOperator;
import java.util.jar.JarOutputStream;
import java.util.stream.Stream;
import javax.tools.JavaCompiler;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Declared functions (specification 19.7): the index is read as a file, bound against the session class, and called as a request of the instance. */
class DeclaredFunctionsTest {
    private static final String ENGINE = """
            package org.example.fn;

            import com.ash.drishtiplatform.api.engine.*;

            public final class VecEngine implements Engine {
                static { System.setProperty("fn.loaded", "yes"); }
                public Descriptor descriptor() { return Descriptors.of(VecEngine.class, "calc"); }
                public void init(EngineContext c) { }
                public void start() { }
                public void suspend() { }
                public void resume() { }
                public SESSION session(Snapshot s, Inputs i, Control c) { return new VecSession(); }
                public Health health() { return Health.up(java.time.Instant.EPOCH); }
                public EngineStats stats() { return EngineStats.empty(java.time.Instant.EPOCH); }
                public void shutdown() { }
            }
            """;

    private static final String SESSION = """
            package org.example.fn;

            import com.ash.drishtiplatform.api.engine.*;
            import java.util.List;

            public final class VecSession implements Session {
                public Snapshot snapshot() { return null; }
                public long memoryBytes() { return 0; }
                public Answer ask(Request r, Control c) throws EngineException { throw new EngineException("ENG-3003", EngineException.Kind.REFUSED, "no outputs"); }
                public void close() { }

                @EngineFunction(name = "row-sum", version = "1.0", mergeable = true, description = "The sum of the rows")
                public double rowSum(DoubleVectors v, RowSet set) {
                    double s = 0;
                    for (int r : set.toArray()) { for (int j = 0; j < v.width(); j++) { s += v.value(r, j); } }
                    return s;
                }

                @EngineFunction.Merge(name = "row-sum", version = "1.0")
                public double mergeRowSum(List<Double> partials) {
                    double s = 0;
                    for (double d : partials) { s += d; }
                    return s;
                }

                @EngineFunction(name = "in-flight", version = "1.0", description = "The requests in flight while this call runs")
                public int inFlight() { return ((java.util.function.IntSupplier) System.getProperties().get("fn.inflight")).getAsInt(); }

                @EngineFunction(name = "boom", version = "1.0", description = "Always fails")
                public int boom() { throw new IllegalStateException("boom"); }

                @EngineFunction(name = "scale", version = "1.0", description = "x times n, or the text")
                public double scale(double x, long n, boolean b, String s) { return b ? x * n : s.length(); }
            }
            """;

    /** The JAR: both classes compiled with the processor, the descriptor, the services file and the (optionally edited) index. */
    private static Path jar(Path dir, boolean covariant, UnaryOperator<String> edit) throws Exception {
        Path src = Files.createDirectories(dir.resolve("src/org/example/fn"));
        Path classes = Files.createDirectories(dir.resolve("classes"));
        Files.writeString(src.resolve("VecEngine.java"), ENGINE.replace("SESSION", covariant ? "VecSession" : "Session"));
        Files.writeString(src.resolve("VecSession.java"), SESSION);
        JavaCompiler javac = ToolProvider.getSystemJavaCompiler();
        try (StandardJavaFileManager fm = javac.getStandardFileManager(null, null, StandardCharsets.UTF_8)) {
            var task = javac.getTask(null, fm, null, List.of("-proc:full", "-classpath", Path.of(DiscoveryLoadsNoClassTest.location(Engine.class)).toString(),
                    "-d", classes.toString()), null, fm.getJavaFileObjects(src.resolve("VecEngine.java"), src.resolve("VecSession.java")));
            task.setProcessors(List.of(new FunctionIndexProcessor()));
            assertThat(task.call()).as("the fixture compiles").isTrue();
        }
        Path out = dir.resolve("vec-1.0.0.jar");
        try (JarOutputStream o = new JarOutputStream(Files.newOutputStream(out)); Stream<Path> s = Files.walk(classes)) {
            for (Path p : s.filter(Files::isRegularFile).sorted().toList()) {
                String name = classes.relativize(p).toString().replace('\\', '/');
                byte[] bytes = Files.readAllBytes(p);
                if (name.equals(DeclaredFunctions.INDEX)) {
                    bytes = edit.apply(new String(bytes, StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8);
                }
                DiscoveryLoadsNoClassTest.entry(o, name, bytes);
            }
            DiscoveryLoadsNoClassTest.entry(o, "META-INF/drishti-engine/calc.engine.yaml", EngineJarTest.DESCRIPTOR.getBytes(StandardCharsets.UTF_8));
            DiscoveryLoadsNoClassTest.entry(o, EngineJar.SERVICES, "org.example.fn.VecEngine\n".getBytes(StandardCharsets.UTF_8));
        }
        return out;
    }

    private static EngineJar open(Path jar) {
        return EngineJar.open(jar, DeclaredFunctionsTest.class.getClassLoader(), Provided.of("1.1", null, null));
    }

    private static DoubleVectors rows(Lease lease) {
        DoubleBuffer b = ByteBuffer.allocateDirect(6 * 8).order(ByteOrder.nativeOrder()).asDoubleBuffer();
        b.put(new double[] {1, 2, 10, 20, 100, 200});
        b.clear();
        return VectorViews.doubles(b, 2, lease);
    }

    private static Lease closable(AtomicBoolean open) {
        return new Lease() {
            @Override
            public String version() {
                return "v1";
            }

            @Override
            public boolean open() {
                return open.get();
            }
        };
    }

    @Test
    void readingTheIndexLoadsNoClass(@TempDir Path dir) throws Exception {
        System.clearProperty("fn.loaded");
        try (EngineJar j = open(jar(dir, true, UnaryOperator.identity()))) {
            DeclaredFunctions.Index idx = DeclaredFunctions.read(j);
            assertThat(idx.problems()).isEmpty();
            assertThat(idx.functions()).extracting(DeclaredFunctions.Entry::name).containsExactlyInAnyOrder("row-sum", "in-flight", "boom", "scale");
            assertThat(idx.merges()).extracting(DeclaredFunctions.Entry::name).containsExactly("row-sum");
            assertThat(System.getProperty("fn.loaded")).as("an engine class initialised at read").isNull();
        }
    }

    @Test
    void bindMakesEveryFunctionAvailable(@TempDir Path dir) throws Exception {
        try (EngineJar j = open(jar(dir, true, UnaryOperator.identity()))) {
            DeclaredFunctions f = DeclaredFunctions.bind(j, j.engines().get(0));
            assertThat(f.list()).hasSize(4).allSatisfy(d -> {
                assertThat(d.state()).as(d.name() + " " + d.reason()).isEqualTo(DeclaredFunction.State.AVAILABLE);
                assertThat(d.engine()).isEqualTo("calc");
                assertThat(d.reason()).isNull();
            });
            assertThat(f.list()).filteredOn(DeclaredFunction::mergeable).extracting(DeclaredFunction::name).containsExactly("row-sum");
        }
    }

    @Test
    void anIndexLineThatDiffersFromTheAnnotationTurnsThatFunctionOff(@TempDir Path dir) throws Exception {
        try (EngineJar j = open(jar(dir, true, t -> t.replace("in-flight\t1.0", "in-flight\t1.1")))) {
            DeclaredFunctions f = DeclaredFunctions.bind(j, j.engines().get(0));
            assertThat(f.list()).filteredOn(d -> d.name().equals("in-flight")).singleElement().satisfies(d -> {
                assertThat(d.state()).isEqualTo(DeclaredFunction.State.OFF);
                assertThat(d.reason()).contains("ENG-1019").contains("differs from the index line");
            });
            assertThat(f.list()).filteredOn(d -> !d.name().equals("in-flight")).allMatch(d -> d.state() == DeclaredFunction.State.AVAILABLE);
        }
    }

    @Test
    void aMalformedIndexLineIsAProblemAndSkipped(@TempDir Path dir) throws Exception {
        try (EngineJar j = open(jar(dir, true, t -> t + "function\tonly\tthree\n"))) {
            DeclaredFunctions.Index idx = DeclaredFunctions.read(j);
            assertThat(idx.problems()).singleElement().satisfies(p -> {
                assertThat(p.code()).isEqualTo("ENG-1019");
                assertThat(p.words()).contains("line ").contains("not a function or merge line");
            });
            assertThat(idx.functions()).hasSize(4);
        }
    }

    @Test
    void aSessionTypedAsPlainSessionTurnsEveryFunctionOff(@TempDir Path dir) throws Exception {
        try (EngineJar j = open(jar(dir, false, UnaryOperator.identity()))) {
            DeclaredFunctions f = DeclaredFunctions.bind(j, j.engines().get(0));
            assertThat(f.list()).hasSize(4).allSatisfy(d -> {
                assertThat(d.state()).isEqualTo(DeclaredFunction.State.OFF);
                assertThat(d.reason()).contains("declare session(...) returning the session class");
            });
        }
    }

    private interface Body {
        void run(DeclaredFunctions f, EngineInstance inst, Session session) throws Exception;
    }

    private void running(Path dir, Body body) throws Exception {
        try (EngineJar j = open(jar(dir, true, UnaryOperator.identity()))) {
            Engine e = j.create(j.engines().get(0));
            EngineInstance inst = new EngineInstance("calc", e, j.classLoader());
            inst.boot(null);
            System.getProperties().put("fn.inflight", (IntSupplier) inst::inFlight);
            try {
                Session s = e.session(Snapshot.of(Map.of()), null, null);
                body.run(DeclaredFunctions.bind(j, j.engines().get(0)), inst, s);
            } finally {
                System.getProperties().remove("fn.inflight");
            }
        }
    }

    @Test
    void callReturnsTheMethodsValueAsOneRequest(@TempDir Path dir) throws Exception {
        running(dir, (f, inst, s) -> {
            DoubleVectors v = rows(Lease.FOREVER);
            assertThat(f.call(inst, s, "row-sum", "1.0", List.of(v, RowSet.range(0, 2)))).isEqualTo(33.0);
            assertThat(f.call(inst, s, "in-flight", "1.0", List.of())).isEqualTo(1);
            assertThat(inst.inFlight()).isZero();
            assertThat(f.call(inst, s, "scale", "1.0", List.of(2, 3, true, "ab"))).isEqualTo(6.0);
            assertThat(f.call(inst, s, "scale", "1.0", List.of(2.5, 3L, false, "abc"))).isEqualTo(3.0);
        });
    }

    @Test
    void anUnknownOrOffFunctionIsRefused(@TempDir Path dir) throws Exception {
        running(dir, (f, inst, s) -> {
            assertThatThrownBy(() -> f.call(inst, s, "nope", "1.0", List.of())).isInstanceOfSatisfying(EngineException.class,
                    x -> assertThat(x.code()).isEqualTo("ENG-3006"));
            assertThatThrownBy(() -> f.call(inst, s, "row-sum", "9.9", List.of())).isInstanceOfSatisfying(EngineException.class,
                    x -> assertThat(x.code()).isEqualTo("ENG-3006"));
        });
        Path other = Files.createDirectories(dir.resolve("off"));
        try (EngineJar j = open(jar(other, true, t -> t.replace("in-flight\t1.0", "in-flight\t1.1")))) {
            Engine e = j.create(j.engines().get(0));
            EngineInstance inst = new EngineInstance("calc", e, j.classLoader());
            inst.boot(null);
            DeclaredFunctions f = DeclaredFunctions.bind(j, j.engines().get(0));
            assertThatThrownBy(() -> f.call(inst, e.session(Snapshot.of(Map.of()), null, null), "in-flight", "1.1", List.of()))
                    .isInstanceOfSatisfying(EngineException.class, x -> assertThat(x.code()).isEqualTo("ENG-3006"));
        }
    }

    @Test
    void aWrongCountOrTypeIsRefusedNamingThePositionAndType(@TempDir Path dir) throws Exception {
        running(dir, (f, inst, s) -> {
            assertThatThrownBy(() -> f.call(inst, s, "row-sum", "1.0", List.of(rows(Lease.FOREVER)))).isInstanceOfSatisfying(EngineException.class, x -> {
                assertThat(x.code()).isEqualTo("ENG-3007");
                assertThat(x.getMessage()).contains("takes 2 argument");
            });
            assertThatThrownBy(() -> f.call(inst, s, "row-sum", "1.0", List.of("x", RowSet.all(1)))).isInstanceOfSatisfying(EngineException.class, x -> {
                assertThat(x.code()).isEqualTo("ENG-3007");
                assertThat(x.getMessage()).contains("argument 1").contains("DoubleVectors");
            });
        });
    }

    @Test
    void aClosedLeaseIsRefusedBeforeTheCallAndDuringIt(@TempDir Path dir) throws Exception {
        running(dir, (f, inst, s) -> {
            AtomicBoolean open = new AtomicBoolean(false);
            assertThatThrownBy(() -> f.call(inst, s, "row-sum", "1.0", List.of(rows(closable(open)), RowSet.all(3)))).isInstanceOfSatisfying(EngineException.class,
                    x -> assertThat(x.code()).isEqualTo("ENG-5024"));
        });
    }

    @Test
    void aFailureIsEng9000(@TempDir Path dir) throws Exception {
        running(dir, (f, inst, s) -> assertThatThrownBy(() -> f.call(inst, s, "boom", "1.0", List.of())).isInstanceOfSatisfying(EngineException.class, x -> {
            assertThat(x.code()).isEqualTo("ENG-9000");
            assertThat(x.getMessage()).contains("boom");
        }));
    }

    @Test
    void aSuspendedInstanceRefuses(@TempDir Path dir) throws Exception {
        running(dir, (f, inst, s) -> {
            inst.suspend("test", Duration.ZERO, () -> { });
            assertThatThrownBy(() -> f.call(inst, s, "in-flight", "1.0", List.of())).isInstanceOfSatisfying(EngineException.class,
                    x -> assertThat(x.code()).isEqualTo("ENG-5023"));
        });
    }

    @Test
    void mergeSumsThePartialsThroughTheMergeMethod(@TempDir Path dir) throws Exception {
        running(dir, (f, inst, s) -> {
            DoubleVectors v = rows(Lease.FOREVER);
            Object a = f.call(inst, s, "row-sum", "1.0", List.of(v, RowSet.range(0, 1)));
            Object b = f.call(inst, s, "row-sum", "1.0", List.of(v, RowSet.range(1, 3)));
            Object whole = f.call(inst, s, "row-sum", "1.0", List.of(v, RowSet.all(3)));
            assertThat(f.merge(inst, s, "row-sum", "1.0", List.of(a, b))).isEqualTo(whole).isEqualTo(333.0);
            assertThatThrownBy(() -> f.merge(inst, s, "boom", "1.0", List.of())).isInstanceOfSatisfying(EngineException.class,
                    x -> assertThat(x.code()).isEqualTo("ENG-3006"));
        });
    }

    @Test
    void anIndexOnTheClassPathIsAnExplicitRefusal() throws Exception {
        java.net.URLClassLoader host = new java.net.URLClassLoader(new java.net.URL[0], getClass().getClassLoader()) {
            @Override
            public java.util.Enumeration<java.net.URL> getResources(String name) throws IOException {
                if (name.equals(DeclaredFunctions.INDEX)) {
                    return java.util.Collections.enumeration(List.of(java.net.URI.create("file:/x/functions.idx").toURL()));
                }
                return super.getResources(name);
            }
        };
        EngineJar cp = EngineJar.classPath(host, Provided.of("1.1", null, null));
        assertThat(cp.functionIndex()).isEmpty();
        assertThat(cp.problems()).anySatisfy(p -> {
            assertThat(p.code()).isEqualTo("ENG-1019");
            assertThat(p.words()).contains("class-path engines declare no functions");
        });
    }
}
