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

/** Date retention: at most N snapshot folders; the least recently used folders go, never one that holds an image in use. */
class KeptDiskDatesTest {

    private static Path[] five(Path root, long base) throws Exception {
        Path[] f = new Path[5];
        for (int d = 0; d < 5; d++) {
            Path dir = Files.createDirectories(root.resolve("date=2026-09-0" + (d + 1)));
            f[d] = KeptTestKit.image(dir, "book", KeptTestKit.INSTANCE, "all", 10, base + d * 1000L);   // d = 0 is the oldest
        }
        return f;
    }

    @Test
    void theTwoLeastRecentlyUsedFoldersGoAndAreRemoved(@TempDir Path root) throws Exception {
        Path[] f = five(root, 5_000_000L);
        KeptDisk disk = new KeptDisk(root, KeptTestKit.INSTANCE, new KeptDisk.Settings(0, 3, Duration.ofMinutes(10)), java.time.Clock.systemUTC(), true);
        assertThat(disk.snapshots()).isEqualTo(5);
        disk.sweep();
        assertThat(f[0]).doesNotExist();
        assertThat(f[1]).doesNotExist();
        assertThat(f[0].getParent()).doesNotExist();
        assertThat(f[2]).exists();
        assertThat(f[4]).exists();
        assertThat(disk.snapshots()).isEqualTo(3);
        assertThat(disk.deleted()).containsEntry("dates", 2L);
    }

    @Test
    void aFolderWithAnImageInUseCountsAsKeptAndTheNextOldestGoes(@TempDir Path root) throws Exception {
        Path[] f = five(root, 5_000_000L);
        KeptDisk disk = new KeptDisk(root, KeptTestKit.INSTANCE, new KeptDisk.Settings(0, 3, Duration.ofMinutes(10)), java.time.Clock.systemUTC(), true);
        disk.holder(new KeptDisk.Holder() {
            @Override public boolean holds(Path file) { return file.equals(f[0]); }
            @Override public boolean drop(Path file) { return false; }          // leased
        });
        disk.sweep();
        assertThat(f[0]).as("leased: kept").exists();
        assertThat(f[1]).doesNotExist();
        assertThat(f[2]).doesNotExist();
        assertThat(f[3]).exists();
        assertThat(disk.snapshots()).as("3 + 1 kept").isEqualTo(3);
    }
}
