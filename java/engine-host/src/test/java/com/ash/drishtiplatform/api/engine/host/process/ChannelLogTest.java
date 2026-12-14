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

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;
import org.junit.jupiter.api.Test;

/** A worker's standard-error lines: a function's own line goes to the logger of its pack, any other as before; the tail keeps the raw lines. */
class ChannelLogTest {

    private static final class Capture extends Handler {
        final List<String> lines = new ArrayList<>();

        @Override
        public synchronized void publish(LogRecord r) {
            lines.add(new SimpleFormatter().formatMessage(r));
        }

        @Override
        public void flush() {
        }

        @Override
        public void close() {
        }
    }

    private static Capture on(String logger) {
        Logger l = Logger.getLogger(logger);
        l.setLevel(Level.ALL);
        Capture c = new Capture();
        l.addHandler(c);
        return c;
    }

    @Test
    void aFunctionLineGoesToTheLoggerOfItsPack() {
        Capture pack = on("drishti.fn.pk");
        Capture worker = on("com.ash.drishtiplatform.api.engine.host.process");
        Channel.logLine("w#1", "fn|drishti.fn.pk|f|r1|hello");
        assertThat(pack.lines).containsExactly("r1 f: hello");
        assertThat(worker.lines).noneMatch(x -> x.contains("hello"));
    }

    @Test
    void aMessageMayHoldTheSeparator() {
        Capture pack = on("drishti.fn.pq");
        Channel.logLine("w#1", "fn|drishti.fn.pq|f|r2|a|b|c");
        assertThat(pack.lines).containsExactly("r2 f: a|b|c");
    }

    @Test
    void aPlainLineIsLoggedAsToday() {
        Capture worker = on("com.ash.drishtiplatform.api.engine.host.process");
        Channel.logLine("w#9", "just a line");
        assertThat(worker.lines).contains("worker w#9: just a line");
    }

    @Test
    void aMalformedFunctionLineIsLoggedAsAPlainLine() {
        Capture worker = on("com.ash.drishtiplatform.api.engine.host.process");
        Channel.logLine("w#8", "fn|a|b");
        assertThat(worker.lines).contains("worker w#8: fn|a|b");
    }

    @Test
    void aLoggerNameThatIsNotDottedLowerCaseWordsIsLoggedAsAPlainLine() {
        Capture worker = on("com.ash.drishtiplatform.api.engine.host.process");
        Channel.logLine("w#7", "fn|Com.Evil|f|r|x");
        Channel.logLine("w#7", "fn||f|r|y");
        assertThat(worker.lines).contains("worker w#7: fn|Com.Evil|f|r|x", "worker w#7: fn||f|r|y");
    }

    @Test
    void theTailKeepsTheRawLines() throws Exception {
        Process p = new ProcessBuilder("sh", "-c", "echo 'fn|drishti.fn.pk|f|r1|hello' >&2; echo plain >&2").start();
        Channel ch = new Channel("w#t", p, c -> {
        });
        long until = System.nanoTime() + 10_000_000_000L;
        while (!ch.tail().contains("plain") && System.nanoTime() < until) {
            Thread.sleep(20);
        }
        assertThat(ch.tail()).isEqualTo("fn|drishti.fn.pk|f|r1|hello | plain");
    }
}
