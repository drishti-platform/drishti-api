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
package com.ash.drishtiplatform.api.engine.guards;

import com.ash.drishtiplatform.tools.guards.kit.GuardFiles;
import java.nio.file.Path;
import java.util.List;

/** The repository as the guards read it. */
final class Repo {

    /** The root: the build names it outright ({@code engine.repo.root}), never the folder the JVM started in. */
    static final Path ROOT = Path.of(System.getProperty("engine.repo.root", "../..")).toAbsolutePath().normalize();
    static final Path JAVA = ROOT.resolve("java");

    /** The modules with main sources, and the package roots each publishes. */
    static final List<List<String>> MODULES = List.of(
            List.of("engine-api", "com.ash.drishtiplatform.api.engine", "com.ash.drishtiplatform.api.engine.text"),
            List.of("engine-host", "com.ash.drishtiplatform.api.engine.host", "com.ash.drishtiplatform.api.engine.host.process"),
            List.of("engine-host-arrow", "com.ash.drishtiplatform.api.engine.host.arrow"),
            List.of("engine-math", "com.ash.drishtiplatform.api.engine.math"),
            List.of("engine-processor", "com.ash.drishtiplatform.api.engine.processor"),
            List.of("engine-inputs-files", "com.ash.drishtiplatform.api.engine.inputs"),
            List.of("engine-cli", "com.ash.drishtiplatform.api.engine.cli"),
            List.of("engine-tck", "com.ash.drishtiplatform.api.engine.tck"));

    private Repo() {
    }

    static List<Path> files(Path root, String... suffixes) {
        // the Module SDK's templates (archetype-resources) carry their publisher's header once a module is generated
        return GuardFiles.files(root, suffixes).stream().filter(p -> !p.toString().contains("/archetype-resources/")).toList();
    }

    static String read(Path p) {
        return GuardFiles.read(p);
    }

    static String rel(Path p) {
        return GuardFiles.rel(ROOT, p);
    }
}
