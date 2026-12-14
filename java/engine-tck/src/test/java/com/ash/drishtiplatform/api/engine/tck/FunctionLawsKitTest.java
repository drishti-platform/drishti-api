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

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.api.engine.Engine;
import com.ash.drishtiplatform.api.engine.Session;
import com.ash.drishtiplatform.api.engine.Snapshot;
import com.ash.drishtiplatform.api.engine.host.Budget;
import com.ash.drishtiplatform.api.engine.host.EngineInstance;
import com.ash.drishtiplatform.api.engine.host.EngineJar;
import com.ash.drishtiplatform.api.engine.host.HostContext;
import com.ash.drishtiplatform.api.engine.host.Provided;
import com.ash.drishtiplatform.api.engine.processor.FunctionIndexProcessor;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.stream.Stream;
import javax.tools.JavaCompiler;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The kit's merge law and no-copy rule of declared functions ({@link FunctionLaws}, specification 19.7): a mergeable sum that is right
 * holds both; a merge that drops one partial breaks the merge law; a function that copies its vectors breaks the no-copy rule; a function
 * with a {@code Columns} parameter is reported as not exercised, in words.
 */
class FunctionLawsKitTest {
    @TempDir
    Path dir;

    private static final String DESCRIPTOR = """
            engine: 1
            id: calc
            version: 1.0.0
            title: A calculator
            about: Sums rows.
            publisher: { id: org.example, name: Example }
            product: example-lab
            api: "0.1.5"
            inputs: {}
            outputs:
              sum:
                title: Sum
                about: the sum
                shape: row
                columns:
                  - { name: SUM, type: number, nullable: false, label: Sum }
            """;

    private static final String ENGINE = """
            package org.example.fn;
            import com.ash.drishtiplatform.api.engine.*;
            public final class FnEngine implements Engine {
                public Descriptor descriptor() { return Descriptors.of(FnEngine.class, "calc"); }
                public void init(EngineContext c) { }
                public void start() { }
                public void suspend() { }
                public void resume() { }
                public FnSession session(Snapshot s, Inputs i, Control c) { return new FnSession(); }
                public Health health() { return Health.up(java.time.Instant.EPOCH); }
                public EngineStats stats() { return EngineStats.empty(java.time.Instant.EPOCH); }
                public void shutdown() { }
            }
            """;

    private static final String SESSION = """
            package org.example.fn;
            import com.ash.drishtiplatform.api.engine.*;
            import java.util.List;
            public final class FnSession implements Session {
                public Snapshot snapshot() { return null; }
                public long memoryBytes() { return 0; }
                public Answer ask(Request r, Control c) throws EngineException { throw new EngineException("ENG-3003", EngineException.Kind.REFUSED, "none"); }
                public void close() { }
                BODY
            }
            """;

    private static final String SUM = """
                @EngineFunction(name = "sum", version = "1.0", description = "The sum of the rows", mergeable = true)
                public double sum(DoubleVectors v, RowSet r) {
                    double[] acc = new double[v.width()];
                    v.addInto(acc, r);
                    double s = 0;
                    for (double x : acc) { s += x; }
                    return s;
                }
                @EngineFunction.Merge(name = "sum", version = "1.0")
                public double mergeSum(List<Double> partials) {
                    double s = 0;
                    for (int i = 0; i < partials.size() DROP; i++) { s += partials.get(i); }
                    return s;
                }
            """;

    private static final String COPY = """
                @EngineFunction(name = "copy", version = "1.0", description = "Sums a copy of the rows")
                public double copy(DoubleVectors v, RowSet r) {
                    double[][] c = new double[v.rows()][v.width()];
                    double s = 0;
                    for (int i = 0; i < v.rows(); i++) {
                        for (int j = 0; j < v.width(); j++) { c[i][j] = v.value(i, j); s += c[i][j]; }
                    }
                    return s;
                }
            """;

    private static final String COLUMNS = """
                @EngineFunction(name = "cols", version = "1.0", description = "Takes columns", mergeable = true)
                public double cols(Columns c, RowSet r) { return 1; }
                @EngineFunction.Merge(name = "cols", version = "1.0")
                public double mergeCols(List<Double> p) { return 1; }
            """;

    private Path jar(String body) throws Exception {
        Path src = Files.createDirectories(dir.resolve("src"));
        Path classes = Files.createDirectories(dir.resolve("classes"));
        Files.writeString(src.resolve("FnEngine.java"), ENGINE);
        Files.writeString(src.resolve("FnSession.java"), SESSION.replace("BODY", body));
        JavaCompiler javac = ToolProvider.getSystemJavaCompiler();
        try (StandardJavaFileManager fm = javac.getStandardFileManager(null, null, StandardCharsets.UTF_8)) {
            String api = Path.of(Engine.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
            var task = javac.getTask(null, fm, null, List.of("-proc:full", "-classpath", api, "-d", classes.toString()), null,
                    fm.getJavaFileObjects(src.resolve("FnEngine.java"), src.resolve("FnSession.java")));
            task.setProcessors(List.of(new FunctionIndexProcessor()));
            assertThat(task.call()).isTrue();
        }
        Path jar = dir.resolve("fn-1.0.0.jar");
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar)); Stream<Path> s = Files.walk(classes)) {
            for (Path p : s.filter(Files::isRegularFile).sorted().toList()) {
                put(out, classes.relativize(p).toString().replace('\\', '/'), Files.readAllBytes(p));
            }
            put(out, "META-INF/drishti-engine/calc.engine.yaml", DESCRIPTOR.getBytes(StandardCharsets.UTF_8));
            put(out, EngineJar.SERVICES, "org.example.fn.FnEngine\n".getBytes(StandardCharsets.UTF_8));
        }
        return jar;
    }

    private static void put(JarOutputStream out, String name, byte[] bytes) throws java.io.IOException {
        out.putNextEntry(new JarEntry(name));
        out.write(bytes);
        out.closeEntry();
    }

    private List<Result> laws(String body) throws Exception {
        try (EngineJar j = EngineJar.open(jar(body), FunctionLawsKitTest.class.getClassLoader(), Provided.of("1.1", null, null))) {
            EngineJar.Registered reg = j.engines().get(0);
            Engine e = j.create(reg);
            java.util.concurrent.ExecutorService ex = java.util.concurrent.Executors.newSingleThreadExecutor();
            try (EngineInstance inst = new EngineInstance("calc", e, j.classLoader())) {
                inst.boot(new HostContext(e.descriptor(), new TreeMap<>(), dir, java.time.Clock.systemUTC(), ex, new Budget(64L << 20), Map.of(),
                        x -> java.util.Optional.empty(), x -> new TreeMap<>()));
                Session s = e.session(Snapshot.of(Map.of()), null, null);
                return FunctionLaws.check(j, reg, inst, s);
            } finally {
                ex.shutdownNow();
            }
        }
    }

    @Test
    void aRightMergeableSumHoldsTheMergeLawAndDoesNotCopy() throws Exception {
        List<Result> r = laws(SUM.replace(" DROP", ""));
        assertThat(r).extracting(Result::check).containsExactly("merge law", "no copy of the input");
        assertThat(r).allSatisfy(x -> assertThat(x.ok()).as(x.check() + ": " + x.words()).isTrue());
    }

    @Test
    void aMergeThatDropsOnePartialBreaksTheMergeLaw() throws Exception {
        List<Result> r = laws(SUM.replace(" DROP", " - 1"));
        assertThat(r).filteredOn(x -> x.check().equals("merge law")).singleElement().satisfies(x -> {
            assertThat(x.ok()).isFalse();
            assertThat(x.words()).startsWith("sum: merge ").contains("whole");
        });
    }

    @Test
    void aFunctionThatCopiesItsVectorsBreaksTheNoCopyRule() throws Exception {
        List<Result> r = laws(COPY);
        assertThat(r).singleElement().satisfies(x -> {
            assertThat(x.check()).isEqualTo("no copy of the input");
            assertThat(x.ok()).isFalse();
            assertThat(x.words()).contains("copy allocated").contains("it copies its vectors");
        });
    }

    @Test
    void aFunctionWithAColumnsParameterIsReportedAsNotExercised() throws Exception {
        List<Result> r = laws(COLUMNS);
        assertThat(r).singleElement().satisfies(x -> {
            assertThat(x.check()).isEqualTo("merge law");
            assertThat(x.ok()).isTrue();
            assertThat(x.words()).isEqualTo("not exercised: no kit data for Columns");
        });
    }
}
