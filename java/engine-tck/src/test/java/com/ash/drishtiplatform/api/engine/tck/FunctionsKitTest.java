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
import com.ash.drishtiplatform.api.engine.host.DeclaredFunctions;
import com.ash.drishtiplatform.api.engine.host.EngineJar;
import com.ash.drishtiplatform.api.engine.host.Provided;
import com.ash.drishtiplatform.api.engine.processor.FunctionIndexProcessor;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.stream.Stream;
import javax.tools.JavaCompiler;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The kit's group {@code functions}: the index, the binding and the session class of an engine JAR's declared functions. */
class FunctionsKitTest {
    @TempDir
    Path dir;

    private static final String DESCRIPTOR = """
            engine: 1
            id: calc
            version: 1.0.0
            title: A calculator
            about: Adds two numbers.
            publisher: { id: org.example, name: Example }
            product: example-lab
            api: "0.1.5"
            inputs: {}
            outputs:
              sum:
                title: Sum
                about: a plus b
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
                public SESSION session(Snapshot s, Inputs i, Control c) { return null; }
                public Health health() { return Health.up(java.time.Instant.EPOCH); }
                public EngineStats stats() { return EngineStats.empty(java.time.Instant.EPOCH); }
                public void shutdown() { }
            }
            """;

    private static final String SESSION = """
            package org.example.fn;
            import com.ash.drishtiplatform.api.engine.*;
            public final class FnSession implements Session {
                public Snapshot snapshot() { return null; }
                public long memoryBytes() { return 0; }
                public Answer ask(Request r, Control c) throws EngineException { throw new EngineException("ENG-3003", EngineException.Kind.REFUSED, "none"); }
                public void close() { }
                ANNOTATION
                public double one(RowSet r) { return 1; }
            }
            """;

    /** An engine JAR; {@code annotated}: the function is declared; {@code index}: the processor ran; {@code covariant}: session(...) returns FnSession. */
    private Path jar(boolean annotated, boolean index, boolean covariant) throws Exception {
        Path src = Files.createDirectories(dir.resolve("src"));
        Path classes = Files.createDirectories(dir.resolve("classes"));
        Files.writeString(src.resolve("FnEngine.java"), ENGINE.replace("SESSION", covariant ? "FnSession" : "Session"));
        Files.writeString(src.resolve("FnSession.java"), SESSION.replace("ANNOTATION",
                annotated ? "@EngineFunction(name = \"one\", version = \"1.0\", description = \"One\")" : ""));
        JavaCompiler javac = ToolProvider.getSystemJavaCompiler();
        try (StandardJavaFileManager fm = javac.getStandardFileManager(null, null, StandardCharsets.UTF_8)) {
            String api = Path.of(Engine.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
            var task = javac.getTask(null, fm, null, List.of(index ? "-proc:full" : "-proc:none", "-classpath", api, "-d", classes.toString()), null,
                    fm.getJavaFileObjects(src.resolve("FnEngine.java"), src.resolve("FnSession.java")));
            if (index) {
                task.setProcessors(List.of(new FunctionIndexProcessor()));
            }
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
        OutputStream o = out;
        o.write(bytes);
        out.closeEntry();
    }

    private List<Result> check(Path jar) throws Exception {
        try (EngineJar j = EngineJar.open(jar, FunctionsKitTest.class.getClassLoader(), Provided.of("1.1", null, null))) {
            assertThat(j.engines()).hasSize(1);
            return Functions.check(j, j.engines().get(0));
        }
    }

    @Test
    void aDeclaredFunctionWithItsIndexPassesEveryRule() throws Exception {
        List<Result> r = check(jar(true, true, true));
        assertThat(r).extracting(Result::check).containsExactly("index matches annotations", "every function available", "session class declared");
        assertThat(r).allSatisfy(x -> {
            assertThat(x.group()).isEqualTo("functions");
            assertThat(x.ok()).as(x.check() + ": " + x.words()).isTrue();
        });
    }

    @Test
    void theSameClassesWithoutTheIndexSayHowToGetOne() throws Exception {
        List<Result> r = check(jar(true, false, true));
        assertThat(r.get(0).ok()).isFalse();
        assertThat(r.get(0).words()).contains("no function index").contains("annotationProcessorPaths");
    }

    @Test
    void aSessionTypedAsPlainSessionFails() throws Exception {
        List<Result> r = check(jar(true, true, false));
        assertThat(r).filteredOn(x -> x.check().equals("session class declared")).singleElement().satisfies(x -> {
            assertThat(x.ok()).isFalse();
            assertThat(x.words()).contains("declare session(...) returning the session class");
        });
        assertThat(r).filteredOn(x -> x.check().equals("every function available")).singleElement().satisfies(x -> assertThat(x.ok()).isFalse());
    }

    @Test
    void aJarWithNoAnnotationsHasOnePassingResult() throws Exception {
        List<Result> r = check(jar(false, true, true));
        assertThat(r).singleElement().satisfies(x -> {
            assertThat(x.ok()).isTrue();
            assertThat(x.words()).isEqualTo("no declared functions");
        });
        assertThat(DeclaredFunctions.INDEX).endsWith("functions.idx");
    }
}
