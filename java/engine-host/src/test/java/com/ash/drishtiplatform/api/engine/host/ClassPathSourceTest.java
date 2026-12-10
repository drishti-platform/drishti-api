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

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The class-path source: engines the host ships once, on its own class path, registered by a services file, are found and checked exactly
 * as an engine of a JAR is; an engine id found both on the class path and in the lib folder is refused, so an engine's classes exist once.
 */
class ClassPathSourceTest {

    private static final String STUB = "public class Calc { static final String ID = \"calc\"; }";

    /** A class-path root holding the stub class, its services file and its descriptor. */
    private static ClassLoader root(Path dir) throws Exception {
        Path src = Files.writeString(dir.resolve("Calc.java"), STUB);
        Path classes = Files.createDirectories(dir.resolve("classes"));
        assertThat(javax.tools.ToolProvider.getSystemJavaCompiler().run(null, null, null, "-d", classes.toString(), src.toString())).isZero();
        Files.createDirectories(classes.resolve("META-INF/services"));
        Files.writeString(classes.resolve("META-INF/services/" + EngineJar.SERVICES.substring("META-INF/services/".length())), "Calc\n");
        Files.createDirectories(classes.resolve("META-INF/drishti-engine"));
        Files.writeString(classes.resolve("META-INF/drishti-engine/calc.engine.yaml"), EngineJarTest.DESCRIPTOR, StandardCharsets.UTF_8);
        return new URLClassLoader(new URL[] {classes.toUri().toURL()}, ClassLoader.getPlatformClassLoader());
    }

    @Test
    void anEngineOfTheClassPathIsFoundAndCheckedLikeOneOfAJar(@TempDir Path dir) throws Exception {
        try (URLClassLoader host = (URLClassLoader) root(dir)) {
            EngineJar cp = EngineJar.classPath(host, Provided.of("1.1", null, null));
            assertThat(cp.isClassPath()).isTrue();
            assertThat(cp.classLoader()).isSameAs(host);
            assertThat(cp.engines()).singleElement().satisfies(r -> {
                assertThat(r.id()).isEqualTo("calc");
                assertThat(r.version()).isEqualTo("1.0.0");
                assertThat(r.ok()).isTrue();
            });
            try (EngineLib lib = EngineLib.scan(dir.resolve("no-lib"), host, Provided.of("1.1", null, null), Map.of("calc", true), Licence.ALL, cp)) {
                assertThat(lib.entry("calc").state()).isEqualTo(EngineLib.State.RUNNING);
                assertThat(lib.entry("calc").words()).contains("class-path");
            }
        }
    }

    @Test
    void anEngineTooNewForTheHostIsBlockedOnTheClassPathToo(@TempDir Path dir) throws Exception {
        try (URLClassLoader host = (URLClassLoader) root(dir)) {
            EngineJar cp = EngineJar.classPath(host, new Provided("0.0", null, null, null));
            assertThat(cp.engines()).singleElement().satisfies(r -> assertThat(r.problems()).anyMatch(p -> p.code().equals("ENG-1002")));
        }
    }

    @Test
    void anIdOnTheClassPathAndInTheLibFolderIsRefusedAtStart(@TempDir Path dir) throws Exception {
        try (URLClassLoader host = (URLClassLoader) root(dir)) {
            Path lib = Files.createDirectories(dir.resolve("lib"));
            try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(lib.resolve("calc-1.0.0.jar")))) {
                out.putNextEntry(new JarEntry("Calc.class"));
                out.write(Files.readAllBytes(dir.resolve("classes/Calc.class")));
                out.putNextEntry(new JarEntry(EngineJar.SERVICES));
                out.write("Calc\n".getBytes(StandardCharsets.UTF_8));
                out.putNextEntry(new JarEntry("META-INF/drishti-engine/calc.engine.yaml"));
                out.write(EngineJarTest.DESCRIPTOR.getBytes(StandardCharsets.UTF_8));
            }
            Provided provided = Provided.of("1.1", null, null);
            try (EngineLib lib2 = EngineLib.scan(lib, host, provided, Map.of("calc", true), Licence.ALL, EngineJar.classPath(host, provided))) {
                EngineLib.Entry e = lib2.entry("calc");
                assertThat(e.state()).isEqualTo(EngineLib.State.BLOCKED);
                assertThat(e.code()).isEqualTo("ENG-1006");
                assertThat(e.words()).contains("class path").contains("calc-1.0.0.jar");
            }
            try (EngineLib jarOnly = EngineLib.scan(lib, host, provided, Map.of("calc", true), Licence.ALL)) {
                assertThat(jarOnly.entry("calc").state()).isEqualTo(EngineLib.State.RUNNING);          // without the class-path source nothing changes
            }
        }
    }
}
