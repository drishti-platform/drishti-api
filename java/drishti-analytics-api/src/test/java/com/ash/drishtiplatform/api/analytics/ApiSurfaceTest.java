/*
 * Project Drishti · Any data. Any domain. One grammar.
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
package com.ash.drishtiplatform.api.analytics;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.lake.tck.TestRoots;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * The published surface of the Analytics API: the types and the public methods of {@code api.analytics} (frozen) and {@code api.analytics.preview}
 * (outside the promise), against {@code src/test/resources/analytics-api-surface.txt}. A change here is an API change: regenerate with
 * {@code -Dsurface.write=true} and say so. The frozen package never imports the preview one.
 */
class ApiSurfaceTest {

    private static final String ROOT = "com.ash.drishtiplatform.api.analytics";

    private static Path classes() throws URISyntaxException {
        return Path.of(ApiSurfaceTest.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getParent().resolve("classes");
    }

    private static List<String> live() throws Exception {
        Path root = classes();
        List<String> now = new ArrayList<>();
        try (Stream<Path> files = Files.walk(root)) {
            for (Path f : files.filter(p -> p.toString().endsWith(".class")).sorted().toList()) {
                String name = root.relativize(f).toString().replace('/', '.').replace('\\', '.').replaceAll("\\.class$", "");
                Class<?> c = Class.forName(name, false, ApiSurfaceTest.class.getClassLoader());
                if (!Modifier.isPublic(c.getModifiers()) || c.isAnonymousClass()) {
                    continue;
                }
                String shortName = c.getName().substring(ROOT.length() + 1);
                now.add(shortName);
                for (Method m : c.getDeclaredMethods()) {
                    if (Modifier.isPublic(m.getModifiers()) && !m.isSynthetic()) {
                        now.add("  " + shortName + " " + m.toGenericString());
                    }
                }
            }
        }
        java.util.Collections.sort(now);
        return now;
    }

    @Test
    void surfaceIsTheBaseline() throws Exception {
        List<String> now = live();
        Path file = Path.of(TestRoots.module(), "src", "test", "resources", "analytics-api-surface.txt");
        if (Boolean.getBoolean("surface.write")) {
            Files.createDirectories(file.getParent());
            Files.write(file, now, StandardCharsets.UTF_8);
        }
        assertThat(now).isEqualTo(Files.readAllLines(file, StandardCharsets.UTF_8));
    }

    @Test
    void theFrozenPackageNeverImportsThePreviewOne() throws Exception {
        Path src = Path.of(TestRoots.module(), "src", "main", "java", ROOT.replace('.', '/'));
        try (Stream<Path> files = Files.list(src)) {
            for (Path f : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                assertThat(Files.readString(f, StandardCharsets.UTF_8)).as("%s names the preview package", f.getFileName())
                        .doesNotContain(ROOT + ".preview");
            }
        }
    }
}
