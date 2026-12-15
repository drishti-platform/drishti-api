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

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The first use of a file in a process stamps its time so the order survives a restart; later uses stay in memory. */
class KeptDiskTouchTest {

    @Test
    void theFirstUseStampsTheFileOnce(@TempDir Path root) throws Exception {
        Path day = Files.createDirectories(root.resolve("date=2026-09-30"));
        Path f = KeptTestKit.image(day, "book", KeptTestKit.INSTANCE, "all", 10, 1_000L);
        KeptTestKit.Moving clock = new KeptTestKit.Moving(9_000_000L);
        KeptDisk disk = new KeptDisk(root, KeptTestKit.INSTANCE, new KeptDisk.Settings(0, 0, Duration.ofMinutes(10)), clock, true);
        assertThat(disk.touches()).isZero();
        disk.used(f);
        assertThat(Files.getLastModifiedTime(f).toMillis()).isEqualTo(9_000_000L);
        clock.advance(Duration.ofSeconds(5));
        disk.used(f);
        assertThat(Files.getLastModifiedTime(f).toMillis()).as("not written again").isEqualTo(9_000_000L);
        assertThat(disk.touches()).isEqualTo(1);
    }
}
