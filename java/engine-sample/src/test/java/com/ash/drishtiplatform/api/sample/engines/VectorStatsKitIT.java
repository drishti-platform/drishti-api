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
package com.ash.drishtiplatform.api.sample.engines;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.api.engine.DoubleVectors;
import com.ash.drishtiplatform.api.engine.Engine;
import com.ash.drishtiplatform.api.engine.Lease;
import com.ash.drishtiplatform.api.engine.RowSet;
import com.ash.drishtiplatform.api.engine.Session;
import com.ash.drishtiplatform.api.engine.Snapshot;
import com.ash.drishtiplatform.api.engine.VectorViews;
import com.ash.drishtiplatform.api.engine.host.DeclaredFunction;
import com.ash.drishtiplatform.api.engine.host.DeclaredFunctions;
import com.ash.drishtiplatform.api.engine.host.EngineInstance;
import com.ash.drishtiplatform.api.engine.host.EngineJar;
import com.ash.drishtiplatform.api.engine.tck.KitRun;
import com.ash.drishtiplatform.api.engine.tck.Result;
import com.ash.drishtiplatform.api.sample.fixtures.VectorStatsEngine;
import com.ash.drishtiplatform.math.core.Vec;
import com.ash.drishtiplatform.math.stats.robust.Robust;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.DoubleBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The fixture engine vector-stats packed as an engine JAR: the kit's {@code delivery} and {@code functions} groups hold (API 0.1.5, Drishti Math stated,
 * no platform class bundled), then its two declared functions run through {@link DeclaredFunctions} as requests of a real {@link EngineInstance}.
 */
class VectorStatsKitIT {
    @TempDir
    Path dir;

    private Path pack() throws Exception {
        Path classes = Path.of(VectorStatsEngine.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        Path jar = dir.resolve("vector-stats-1.0.0.jar");
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
            for (String n : List.of("com/ash/drishtiplatform/api/sample/fixtures/VectorStatsEngine.class", "com/ash/drishtiplatform/api/sample/fixtures/VectorStatsSession.class",
                    DeclaredFunctions.INDEX, "fixtures/vector-stats.engine.yaml")) {
                put(out, n, Files.readAllBytes(classes.resolve(n)));
            }
            put(out, "META-INF/drishti-engine/vector-stats.engine.yaml", Files.readAllBytes(classes.resolve("fixtures/vector-stats.engine.yaml")));
            put(out, EngineJar.SERVICES, (VectorStatsEngine.class.getName() + "\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        return jar;
    }

    private static void put(JarOutputStream out, String name, byte[] bytes) throws java.io.IOException {
        out.putNextEntry(new JarEntry(name));
        out.write(bytes);
        out.closeEntry();
    }

    private static DoubleVectors rows() {
        DoubleBuffer b = ByteBuffer.allocateDirect(8 * 8).order(ByteOrder.nativeOrder()).asDoubleBuffer();
        b.put(new double[] {1, 2, 3, 4, 10, 20, 30, 50});
        b.clear();
        return VectorViews.doubles(b, 4, Lease.FOREVER);
    }

    @Test
    void theKitsDeliveryAndFunctionsGroupsHoldAndTheFunctionsRun() throws Exception {
        Path jar = pack();
        Path cases = Files.createDirectories(dir.resolve("cases"));
        try (java.io.InputStream in = getClass().getResourceAsStream("/vector-stats-cases/none.yaml")) {
            Files.copy(in, cases.resolve("none.yaml"));
        }
        List<KitRun.Report> reports = KitRun.jar(jar, new KitRun.Settings(cases, Files.createDirectories(dir.resolve("out")), null, null));
        assertThat(reports).hasSize(1);
        List<Result> mine = reports.get(0).results().stream().filter(r -> r.group().equals("delivery") || r.group().equals("functions")).toList();
        assertThat(mine).as("delivery and functions lines").isNotEmpty();
        assertThat(mine).allSatisfy(r -> assertThat(r.ok()).as(r.group() + "/" + r.check() + ": " + r.words()).isTrue());
        assertThat(mine).extracting(Result::group).contains("functions");

        try (EngineJar j = EngineJar.open(jar, getClass().getClassLoader(), com.ash.drishtiplatform.api.engine.tck.Kit.provided())) {
            Engine e = j.create(j.engines().get(0));
            EngineInstance inst = new EngineInstance("vector-stats", e, j.classLoader());
            java.util.concurrent.ExecutorService ex = java.util.concurrent.Executors.newSingleThreadExecutor();
            inst.boot(new com.ash.drishtiplatform.api.engine.host.HostContext(e.descriptor(), new java.util.TreeMap<>(), dir, java.time.Clock.systemUTC(), ex,
                    new com.ash.drishtiplatform.api.engine.host.Budget(64L << 20), Map.of(), x -> java.util.Optional.empty(), x -> new java.util.TreeMap<>()));
            DeclaredFunctions f = DeclaredFunctions.bind(j, j.engines().get(0));
            assertThat(f.list()).extracting(DeclaredFunction::state).containsOnly(DeclaredFunction.State.AVAILABLE);
            Session s = e.session(Snapshot.of(Map.of()), null, null);
            DoubleVectors v = rows();
            Object mad = f.call(inst, s, "row-mad", "1.0", List.of(v, 1));
            assertThat((double) mad).isEqualTo(Robust.mad(Vec.of(10, 20, 30, 50), false));
            double whole = (double) f.call(inst, s, "row-sum", "1.0", List.of(v, RowSet.range(0, 2)));
            double a = (double) f.call(inst, s, "row-sum", "1.0", List.of(v, RowSet.range(0, 1)));
            double b = (double) f.call(inst, s, "row-sum", "1.0", List.of(v, RowSet.range(1, 2)));
            assertThat(whole).isEqualTo(120.0);
            assertThat((double) f.merge(inst, s, "row-sum", "1.0", List.of(a, b))).isEqualTo(whole);
        }
    }
}
