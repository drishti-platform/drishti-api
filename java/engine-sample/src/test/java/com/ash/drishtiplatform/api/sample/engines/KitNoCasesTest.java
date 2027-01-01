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

import com.ash.drishtiplatform.api.engine.tck.KitRun;
import com.ash.drishtiplatform.api.sample.fixtures.KeyedEngine;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A kit run that matches no case proves nothing, so it fails (gates / cases) and never passes. */
class KitNoCasesTest extends KitFixture {

    @TempDir
    Path out;

    @TempDir
    Path empty;

    @Test
    void aRunWithNoCaseForTheEngineFails() throws Exception {
        Files.createDirectories(out);
        KitRun.Report r = KitRun.type(KeyedEngine.class, new KitRun.Settings(empty, out, null, null));
        assertThat(r.cases()).isZero();
        fails(r.results(), "gates", "cases", "no kit case names engine keyed", "a case file's engine: must be the descriptor's id",
                "add a case file there with engine: keyed", "module kit --id <engine>");
    }

    @Test
    void aRunWithCasesHasNoSuchLine() throws Exception {
        var all = run("keyed", out);
        assertThat(all).noneMatch(l -> l.group().equals("gates") && l.check().equals("cases"));
    }
}
