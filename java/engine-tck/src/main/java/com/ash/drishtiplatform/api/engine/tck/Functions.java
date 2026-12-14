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

import com.ash.drishtiplatform.api.engine.host.ClassFiles;
import com.ash.drishtiplatform.api.engine.host.DeclaredFunction;
import com.ash.drishtiplatform.api.engine.host.DeclaredFunctions;
import com.ash.drishtiplatform.api.engine.host.EngineJar;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.TreeSet;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/**
 * The kit's group {@code functions} (specification 19.7): the declared functions of an engine JAR. Three rules: the index matches the annotations
 * the class files carry (the annotations are read from the class files, no class is loaded for it); every function binds; the session class is
 * declared (a covariant {@code session(...)}). An engine with no declared function gets one passing result. The merge law and the zero-copy rule are
 * {@link FunctionLaws}, run on a live session by {@link KitRun}.
 */
public final class Functions {
    static final String GROUP = "functions";
    private static final String FUNCTION = "Lcom/ash/drishtiplatform/api/engine/EngineFunction;";
    private static final String MERGE = "Lcom/ash/drishtiplatform/api/engine/EngineFunction$Merge;";

    private Functions() {
    }

    /** The declared functions of one engine of {@code jar}, in index order (empty: none, so the laws have nothing to run on). */
    static List<DeclaredFunction> declared(EngineJar jar, EngineJar.Registered reg) {
        return DeclaredFunctions.bind(jar, reg).list();
    }

    /** The results of the group for one registered engine of {@code jar}. */
    public static List<Result> check(EngineJar jar, EngineJar.Registered reg) throws IOException {
        List<Result> out = new ArrayList<>();
        TreeSet<String> annotated = new TreeSet<>();
        if (jar.path() != null && !jar.isClassPath() && java.nio.file.Files.isRegularFile(jar.path())) {
            try (JarFile jf = new JarFile(jar.path().toFile())) {
                Enumeration<JarEntry> en = jf.entries();
                while (en.hasMoreElements()) {
                    JarEntry e = en.nextElement();
                    if (e.getName().endsWith(".class") && !e.getName().startsWith("META-INF/") && !e.getName().endsWith("module-info.class")) {
                        String cn = e.getName().substring(0, e.getName().length() - 6).replace('/', '.');
                        try (InputStream in = jf.getInputStream(e)) {
                            for (ClassFiles.Annotated a : ClassFiles.annotatedMethods(in.readAllBytes())) {
                                if (a.annotation().equals(FUNCTION)) {
                                    annotated.add("function " + cn + " " + a.name() + a.descriptor());
                                } else if (a.annotation().equals(MERGE)) {
                                    annotated.add("merge " + cn + " " + a.name() + a.descriptor());
                                }
                            }
                        }
                    }
                }
            }
        }
        DeclaredFunctions.Index idx = DeclaredFunctions.read(jar);
        TreeSet<String> indexed = new TreeSet<>();
        idx.functions().forEach(x -> indexed.add("function " + x.className() + " " + x.method() + x.descriptor()));
        idx.merges().forEach(x -> indexed.add("merge " + x.className() + " " + x.method() + x.descriptor()));
        String id = reg.id();
        if (annotated.isEmpty() && indexed.isEmpty() && idx.problems().isEmpty()) {
            out.add(Result.ok(GROUP, id, "declared functions", "no declared functions"));
            return out;
        }
        List<String> missing = new ArrayList<>(annotated);
        missing.removeAll(indexed);
        List<String> extra = new ArrayList<>(indexed);
        extra.removeAll(annotated);
        if (missing.isEmpty() && extra.isEmpty() && idx.problems().isEmpty()) {
            out.add(Result.ok(GROUP, id, "index matches annotations", annotated.size() + " declaration(s), all in " + DeclaredFunctions.INDEX));
        } else if (!missing.isEmpty()) {
            out.add(Result.fail(GROUP, id, "index matches annotations", "no function index for " + missing.get(0) + (missing.size() > 1 ? " and " + (missing.size() - 1) + " more" : "")
                    + ": add the engine-processor to maven-compiler-plugin annotationProcessorPaths"));
        } else {
            out.add(Result.fail(GROUP, id, "index matches annotations", !idx.problems().isEmpty() ? idx.problems().get(0).toString()
                    : DeclaredFunctions.INDEX + " names " + extra.get(0) + ", which no class file declares"));
        }
        DeclaredFunctions bound = DeclaredFunctions.bind(jar, reg);
        List<DeclaredFunction> off = bound.list().stream().filter(d -> d.state() == DeclaredFunction.State.OFF).toList();
        if (off.isEmpty()) {
            out.add(Result.ok(GROUP, id, "every function available", bound.list().size() + " function(s) bound"));
        } else {
            out.add(Result.fail(GROUP, id, "every function available", off.get(0).reason() + (off.size() > 1 ? " (and " + (off.size() - 1) + " more)" : "")));
        }
        boolean plain = !bound.list().isEmpty() && bound.list().stream().allMatch(d -> d.reason() != null && d.reason().contains("declare session(...) returning the session class"));
        out.add(plain ? Result.fail(GROUP, id, "session class declared", "declare session(...) returning the session class: the engine's session(...) returns plain Session")
                : Result.ok(GROUP, id, "session class declared", "the session class is the covariant return type of session(...)"));
        return out;
    }
}
