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
package com.ash.drishtiplatform.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.lake.tck.TestRoots;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Guard (i10 W3, contract/helper split): {@code drishti-plugin-api} is the contract plugins, modules and applications import. It holds no helper
 * (files, mapped-file code, pools, the lifecycle machine, resolution implementations: those live in the framework's drishti-common) and its
 * sources import nothing of the framework, Jackson, Spring or Drishti Tools beyond settings (no net, no time, no plugin kit). The pom's enforcer rule holds the same
 * for the compile dependencies.
 */
@Tag("kernel")
class ContractIsLightTest {

    private static final Pattern IMPORT = Pattern.compile("(?m)^\\s*import\\s+(?:static\\s+)?([\\w.]+)");
    private static final List<String> FORBIDDEN = List.of("com.ash.drishtiplatform.framework.", "com.fasterxml.", "org.springframework.", "jakarta.",
            "com.ash.drishtiplatform.tools.codec.", "com.ash.drishtiplatform.tools.concurrent.", "com.ash.drishtiplatform.tools.files.",
            "com.ash.drishtiplatform.tools.net.", "com.ash.drishtiplatform.tools.time.", "com.ash.drishtiplatform.api.pluginkit.");
    /** The helpers that moved out; none may come back. */
    private static final List<String> HELPERS = List.of("FileReplace", "FileMaps", "MappedIdFile", "IdMapFolder", "DatedHitIndex", "HitIndex", "DaySegment", "DayIndexSettings", "DataDir", "DrishtiTools", "ChannelIo",
            "Roots", "ResourcePool", "SitePool", "PoolSettings", "LifecycleMachine", "DependencyGraph", "HealthCalls", "StatsRecorder", "ConfigResolution", "ModuleHomes",
            "ModuleResources", "PackResolver", "TableCatalogue", "SwitchSnapshot");

    private static List<Path> sources() throws IOException {
        try (Stream<Path> s = Files.walk(Path.of(TestRoots.module(), "src", "main", "java"))) {
            return s.filter(p -> p.toString().endsWith(".java")).sorted().toList();
        }
    }

    @Test
    void theContractImportsNothingHeavy() throws IOException {
        List<String> out = new ArrayList<>();
        for (Path f : sources()) {
            var m = IMPORT.matcher(Files.readString(f));
            while (m.find()) {
                String imported = m.group(1);
                if (FORBIDDEN.stream().anyMatch(imported::startsWith)) {
                    out.add(f.getFileName() + " imports " + imported);
                }
            }
        }
        assertThat(out).as("the contract stays light: helpers and their libraries belong to the framework or to drishti-plugin-kit").isEmpty();
    }

    @Test
    void noHelperIsBack() throws IOException {
        List<String> names = new ArrayList<>();
        for (Path f : sources()) {
            names.add(f.getFileName().toString().replace(".java", ""));
        }
        assertThat(names).as("a helper moved to the framework's drishti-common (i10 W3)").doesNotContainAnyElementsOf(HELPERS);
    }

    @Test
    void noResourceOfAMovedHelperIsLeftBehind() throws IOException {
        Path res = Path.of(TestRoots.module(), "src", "main", "resources");
        if (Files.isDirectory(res)) {
            try (Stream<Path> s = Files.walk(res)) {
                assertThat(s.filter(Files::isRegularFile).toList()).as("a resource of a moved helper (module-layout.yaml, module-id-renames.properties) lives in drishti-common").isEmpty();
            }
        }
    }
}
