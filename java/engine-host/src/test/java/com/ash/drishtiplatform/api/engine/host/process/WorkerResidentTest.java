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
package com.ash.drishtiplatform.api.engine.host.process;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ash.drishtiplatform.api.engine.EngineException;
import com.ash.drishtiplatform.api.engine.RequestClass;
import com.ash.drishtiplatform.api.engine.Worker;
import com.ash.drishtiplatform.api.engine.WorkerSpec;
import com.ash.drishtiplatform.api.engine.host.HostControl;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The resident private memory limit (M8 Z1) with a real worker on {@code DRISHTI_PYTHON}, in fork mode (the parent's {@code ChildWatch}) and
 * in warm mode (the in-process watchdog); and the worker's environment, which is an allow-list. The worker is {@code resident_worker.py}.
 */
class WorkerResidentTest {

    private static final long LIMIT = 128L << 20;
    private static final int FILE_MB = 512;

    private Path dir;
    private Path work;
    private Supervisor supervisor;

    @BeforeEach
    void up() throws Exception {
        String python = System.getenv("DRISHTI_PYTHON");
        assertThat(python).as("DRISHTI_PYTHON names the Python interpreter of the tests").isNotBlank();
        String tmp = System.getenv("TMPDIR");
        Path base = Files.createDirectories(Path.of(tmp != null && !tmp.isBlank() ? tmp : System.getProperty("user.home") + "/drishti-bench-scratch/tmp", "m8"));
        dir = Files.createTempDirectory(base, "resident");
        work = Files.createDirectories(dir.resolve("work"));
        Path code = Files.createDirectories(work.resolve("code"));
        try (InputStream in = WorkerResidentTest.class.getResourceAsStream("resident_worker.py")) {
            Files.copy(in, code.resolve("resident_worker.py"));
        }
        supervisor = new Supervisor(dir.resolve("engines"), Supervisor.Os.current(), python);
    }

    @AfterEach
    void down() throws Exception {
        supervisor.close();
        try (Stream<Path> s = Files.walk(dir)) {
            s.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        }
    }

    private Worker start(String mode) throws EngineException {
        return supervisor.workersFor("resident-engine", work).start(new WorkerSpec("res-" + mode, WorkerSpec.Kind.PYTHON, "resident_worker",
                List.of(), List.of("code"), 0, 1, mode, "standard", LIMIT, 0, 0, Duration.ofMinutes(5), Duration.ofSeconds(60), 0.5));
    }

    private static byte[] body(String json) {
        return json.getBytes(StandardCharsets.UTF_8);
    }

    private static String text(byte[] b) {
        return new String(b, StandardCharsets.UTF_8);
    }

    private Path bigFile() throws Exception {
        Path p = dir.resolve("big.bin");
        byte[] block = new byte[1 << 20];
        for (int i = 0; i < block.length; i++) {
            block[i] = (byte) i;
        }
        try (OutputStream out = Files.newOutputStream(p)) {
            for (int i = 0; i < FILE_MB; i++) {
                out.write(block);
            }
        }
        return p;
    }

    @Test
    void aForkChildOverTheCapEndsPyt2072InWords() throws Exception {
        try (Worker w = start("fork")) {
            assertThatThrownBy(() -> w.call("a1", "alloc", body("{\"op\":\"alloc\",\"mb\":300}"), RequestClass.INTERACTIVE, HostControl.open()))
                    .isInstanceOfSatisfying(EngineException.class, e -> {
                        assertThat(e.code()).isEqualTo("PYT-2072");
                        assertThat(e.getMessage()).contains("resident memory above the limit of 128 MB");
                    });
            assertThat(text(w.call("a2", "alloc", body("{\"op\":\"alloc\",\"mb\":20}"), RequestClass.INTERACTIVE, HostControl.open()))).isEqualTo("held");
        }
    }

    @Test
    void aWarmWorkerOverTheCapExits86() throws Exception {
        try (Worker w = start("warm")) {
            assertThatThrownBy(() -> w.call("w1", "alloc", body("{\"op\":\"alloc\",\"mb\":400}"), RequestClass.INTERACTIVE, HostControl.open()))
                    .isInstanceOfSatisfying(EngineException.class, e -> assertThat(e.code()).isEqualTo("ENG-7001"));
            assertThat(w.status().lastExit()).isEqualTo(86);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"fork", "warm"})
    void aMappedFileFarOverTheCapIsReadWithoutAKill(String mode) throws Exception {
        Path big = bigFile();
        try (Worker w = start(mode)) {
            byte[] r = w.call("m1", "mapsum", body("{\"op\":\"mapsum\",\"path\":\"" + big + "\"}"), RequestClass.INTERACTIVE, HostControl.open());
            long expected = 0;
            for (int block = 0; block < FILE_MB; block++) {
                for (int off = 0; off < (1 << 20); off += 4096) {
                    expected += (off + 1) & 0xFF;
                }
            }
            assertThat(Long.parseLong(text(r))).isEqualTo(expected);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"fork", "warm"})
    void theWorkersEnvironmentIsTheAllowListOnly(String mode) throws Exception {
        Set<String> allowed = new HashSet<>(Launch.environment(Supervisor.Os.current(), work, work).keySet());
        try (Worker w = start(mode)) {
            Set<String> seen = new HashSet<>(Arrays.asList(text(w.call("e1", "env", body("{\"op\":\"env\"}"), RequestClass.INTERACTIVE, HostControl.open())).split(",")));
            seen.removeIf(k -> k.startsWith("DRISHTI_WORKER_") || k.equals("LC_CTYPE"));    // the supervisor's own words; Python's locale coercion
            assertThat(allowed).containsAll(seen);
            Set<String> inherited = new HashSet<>(System.getenv().keySet());
            inherited.removeAll(allowed);
            assertThat(seen).as("nothing of the server's environment reaches a worker").doesNotContainAnyElementsOf(inherited);
        }
    }
}
