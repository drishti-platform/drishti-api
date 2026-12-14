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
package com.ash.drishtiplatform.api.engine.processor;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FunctionIndexProcessorTest {
    @TempDir
    Path out;

    private static final String IMPORTS = "import com.ash.drishtiplatform.api.engine.*;\nimport java.util.List;\n";

    /** Compiles in memory with the processor; the errors come back as "line: message". */
    private List<String> compile(Map<String, String> sources) throws IOException {
        JavaCompiler javac = ToolProvider.getSystemJavaCompiler();
        DiagnosticCollector<JavaFileObject> diags = new DiagnosticCollector<>();
        List<JavaFileObject> units = new ArrayList<>();
        sources.forEach((n, text) -> units.add(new SimpleJavaFileObject(URI.create("string:///" + n.replace('.', '/') + ".java"), JavaFileObject.Kind.SOURCE) {
            @Override
            public CharSequence getCharContent(boolean ignore) {
                return text;
            }
        }));
        try (StandardJavaFileManager fm = javac.getStandardFileManager(diags, null, StandardCharsets.UTF_8)) {
            JavaCompiler.CompilationTask t = javac.getTask(null, fm, diags, List.of("-proc:full", "-d", out.toString(), "-classpath", System.getProperty("java.class.path")), null, units);
            t.setProcessors(List.of(new FunctionIndexProcessor()));
            t.call();
        }
        List<String> errors = new ArrayList<>();
        for (Diagnostic<? extends JavaFileObject> d : diags.getDiagnostics()) {
            if (d.getKind() == Diagnostic.Kind.ERROR) {
                errors.add(d.getLineNumber() + ": " + d.getMessage(null));
            }
        }
        return errors;
    }

    private String index() throws IOException {
        Path p = out.resolve(FunctionIndexProcessor.INDEX);
        return Files.exists(p) ? Files.readString(p) : null;
    }

    private static String session(String body) {
        return IMPORTS + "public class S {\n" + body + "\n}\n";
    }

    private static final String GOOD = session("""
              @EngineFunction(name = "row-sum", version = "1.0", mergeable = true, description = "The sum\tof rows")
              public double sum(DoubleVectors v, RowSet set) { return 0; }
              @EngineFunction.Merge(name = "row-sum", version = "1.0")
              public double merge(List<Double> partials) { return 0; }
              @EngineFunction(name = "alpha", version = "2", description = "First")
              public double[] alpha(Columns c, int n, String s, boolean b, long l, double d, FloatVectors f) { return null; }
            """);

    private static final String E = "com/ash/drishtiplatform/api/engine/";

    @Test
    void theIndexHasTheExpectedLinesSortedAndReproducible() throws Exception {
        assertThat(compile(Map.of("S", GOOD))).isEmpty();
        String first = index();
        assertThat(first).isEqualTo("# drishti-engine functions 1\n"
                + "function\tS\talpha\t(L" + E + "Columns;ILjava/lang/String;ZJDL" + E + "FloatVectors;)[D\talpha\t2\tfalse\tFirst\n"
                + "merge\tS\tmerge\t(Ljava/util/List;)D\trow-sum\t1.0\n"
                + "function\tS\tsum\t(L" + E + "DoubleVectors;L" + E + "RowSet;)D\trow-sum\t1.0\ttrue\tThe sum of rows\n");
        Files.delete(out.resolve(FunctionIndexProcessor.INDEX));
        assertThat(compile(Map.of("S", GOOD))).isEmpty();
        assertThat(index()).isEqualTo(first);
    }

    private void refused(String body, String... words) throws IOException {
        List<String> errors = compile(Map.of("S", session(body)));
        assertThat(errors).isNotEmpty();
        for (String w : words) {
            assertThat(String.join("\n", errors)).contains(w);
        }
        assertThat(index()).isNull();
    }

    @Test
    void aNonPublicMethodIsRefusedWithItsElement() throws Exception {
        refused("@EngineFunction(name = \"a\", version = \"1\", description = \"d\") double a(RowSet r) { return 0; }", "must be public");
    }

    @Test
    void aStaticMethodIsRefused() throws Exception {
        refused("@EngineFunction(name = \"a\", version = \"1\", description = \"d\") public static double a(RowSet r) { return 0; }", "not static");
    }

    @Test
    void aNonPublicClassIsRefused() throws Exception {
        List<String> errors = compile(Map.of("S", IMPORTS + "class S {\n@EngineFunction(name = \"a\", version = \"1\", description = \"d\") public double a(RowSet r) { return 0; }\n}\n"));
        assertThat(String.join("\n", errors)).contains("must be public");
    }

    @Test
    void aParameterOutsideTheListIsRefused() throws Exception {
        refused("@EngineFunction(name = \"a\", version = \"1\", description = \"d\") public double a(List<String> r) { return 0; }", "parameter r", "not allowed");
    }

    @Test
    void aResultOutsideTheListIsRefused() throws Exception {
        refused("@EngineFunction(name = \"a\", version = \"1\", description = \"d\") public Object a(RowSet r) { return null; }", "result type java.lang.Object");
    }

    @Test
    void aBlankDescriptionIsRefused() throws Exception {
        refused("@EngineFunction(name = \"a\", version = \"1\", description = \" \") public double a(RowSet r) { return 0; }", "must not be blank");
    }

    @Test
    void aDuplicateNameAndVersionIsRefused() throws Exception {
        refused("@EngineFunction(name = \"a\", version = \"1\", description = \"d\") public double a(RowSet r) { return 0; }\n"
                + "@EngineFunction(name = \"a\", version = \"1\", description = \"e\") public double b(RowSet r) { return 0; }", "declared twice");
    }

    @Test
    void mergeableWithoutMergeIsRefused() throws Exception {
        refused("@EngineFunction(name = \"a\", version = \"1\", mergeable = true, description = \"d\") public double a(RowSet r) { return 0; }", "has no @EngineFunction.Merge");
    }

    @Test
    void mergeWithoutFunctionIsRefused() throws Exception {
        refused("@EngineFunction.Merge(name = \"a\", version = \"1\") public double m(List<Double> p) { return 0; }", "has no @EngineFunction");
    }

    @Test
    void mergeWithAWrongParameterIsRefused() throws Exception {
        refused("@EngineFunction(name = \"a\", version = \"1\", mergeable = true, description = \"d\") public double a(RowSet r) { return 0; }\n"
                + "@EngineFunction.Merge(name = \"a\", version = \"1\") public double m(double p) { return 0; }", "exactly one List<java.lang.Double>");
    }

    @Test
    void aClassWithoutAnnotationsWritesNoIndex() throws Exception {
        assertThat(compile(Map.of("S", session("public int x() { return 1; }")))).isEmpty();
        assertThat(index()).isNull();
    }
}
