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
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Wire types 9 and 10 (engine API 0.1.6): a real Python worker on {@code DRISHTI_PYTHON} asks the host for something during a call, in
 * fork mode (a child, through the per-call pipe) and in warm mode. The worker is {@code hostcall_worker.py}.
 */
class HostCallWireTest {

    @TempDir
    Path dir;

    private Path work;
    private Supervisor supervisor;

    @BeforeEach
    void up() throws Exception {
        String python = System.getenv("DRISHTI_PYTHON");
        assertThat(python).as("DRISHTI_PYTHON names the Python interpreter of the tests").isNotBlank();
        work = Files.createDirectories(dir.resolve("work"));
        Path code = Files.createDirectories(work.resolve("code"));
        try (InputStream in = HostCallWireTest.class.getResourceAsStream("hostcall_worker.py")) {
            Files.copy(in, code.resolve("hostcall_worker.py"));
        }
        supervisor = new Supervisor(dir.resolve("engines"), Supervisor.Os.current(), python);
    }

    @AfterEach
    void down() {
        supervisor.close();
    }

    private Worker start(String mode) throws EngineException {
        return supervisor.workersFor("hostcall-engine", work).start(new WorkerSpec("hc-" + mode, WorkerSpec.Kind.PYTHON, "hostcall_worker",
                List.of(), List.of("code"), 0, 1, mode, "standard", 0, 0, 0, Duration.ofMinutes(5), Duration.ofSeconds(60), 0.5));
    }

    private static byte[] ask(int n, String name) {
        return ("{\"n\":" + n + ",\"name\":\"" + name + "\",\"payload\":\"p\"}").getBytes(StandardCharsets.UTF_8);
    }

    private static String text(byte[] b) {
        return new String(b, StandardCharsets.UTF_8);
    }

    @ParameterizedTest
    @ValueSource(strings = {"fork", "warm"})
    void theHandlersAnswerReachesTheCallAndItsResult(String mode) throws Exception {
        try (Worker w = start(mode)) {
            List<String> seen = new ArrayList<>();
            byte[] r = w.call("r1", "ask", ask(1, "table.get"), RequestClass.INTERACTIVE, HostControl.open(), null, (name, body) -> {
                seen.add(name + ":" + text(body));
                return ("answer to " + text(body)).getBytes(StandardCharsets.UTF_8);
            });
            assertThat(text(r)).isEqualTo("|answer to p0");
            assertThat(seen).containsExactly("table.get:p0");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"fork", "warm"})
    void aHandlersEngineExceptionReachesTheWorkerAsCodeAndWords(String mode) throws Exception {
        try (Worker w = start(mode)) {
            byte[] r = w.call("r2", "ask", ask(1, "x"), RequestClass.INTERACTIVE, HostControl.open(), null, (name, body) -> {
                throw new EngineException("ENG-3008", EngineException.Kind.REFUSED, "not for you");
            });
            assertThat(text(r)).isEqualTo("ENG-3008|not for you");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"fork", "warm"})
    void withoutAHandlerTheWorkerGetsEng7002(String mode) throws Exception {
        try (Worker w = start(mode)) {
            byte[] r = w.call("r3", "ask", ask(1, "x"), RequestClass.INTERACTIVE, HostControl.open(), null, null);
            assertThat(text(r)).isEqualTo("ENG-7002|this call takes no host calls");
            byte[] shorter = w.call("r3b", "ask", ask(1, "x"), RequestClass.INTERACTIVE, HostControl.open());
            assertThat(text(shorter)).isEqualTo("ENG-7002|this call takes no host calls");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"fork", "warm"})
    void aHundredHostCallsInOneCallKeepTheirOrder(String mode) throws Exception {
        try (Worker w = start(mode)) {
            byte[] r = w.call("r4", "ask", ask(100, "n"), RequestClass.INTERACTIVE, HostControl.open(), null,
                    (name, body) -> ("a" + text(body)).getBytes(StandardCharsets.UTF_8));
            String[] lines = text(r).split("\n");
            assertThat(lines).hasSize(100);
            for (int i = 0; i < 100; i++) {
                assertThat(lines[i]).isEqualTo("|ap" + i);
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"fork", "warm"})
    void aHostCallPastTheDeadlineEndsEng5011(String mode) throws Exception {
        try (Worker w = start(mode)) {
            HostControl control = new HostControl(Instant.now().plusMillis(600), Clock.systemUTC(), false);
            assertThatThrownBy(() -> w.call("r5", "ask", ask(1, "slow"), RequestClass.INTERACTIVE, control, null, (name, body) -> {
                try {
                    Thread.sleep(1500);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return body;
            })).isInstanceOfSatisfying(EngineException.class, e -> assertThat(e.code()).isEqualTo("ENG-5011"));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"warm"})
    void aHostCallForAnUnknownCallIsDroppedNotACrash(String mode) throws Exception {
        try (Worker w = start(mode)) {
            assertThat(text(w.call("r6", "stray", ask(0, "x"), RequestClass.INTERACTIVE, HostControl.open()))).isEqualTo("alive");
            assertThat(text(w.call("r7", "ask", ask(1, "x"), RequestClass.INTERACTIVE, HostControl.open(), null,
                    (name, body) -> body))).isEqualTo("|p0");
        }
    }
}
