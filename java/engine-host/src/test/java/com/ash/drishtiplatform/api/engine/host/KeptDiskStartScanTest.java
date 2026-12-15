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
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The start scan (specification 18 rule 8): what an engine can never use is deleted, the rest is adopted by age and counted; other files are left. */
class KeptDiskStartScanTest {

    private static final KeptDisk.Settings NONE = new KeptDisk.Settings(0, 0, Duration.ofMinutes(10));

    @Test
    void theStartScanDeletesWhatCanNeverBeUsedAdoptsTheRestAndLeavesOtherFiles(@TempDir Path root) throws Exception {
        long now = 10_000_000_000L;
        KeptTestKit.Moving clock = new KeptTestKit.Moving(now);
        Path day = Files.createDirectories(root.resolve("date=2026-09-30"));
        Path oldPart = Files.write(day.resolve("a-" + "0".repeat(32) + ".kept.part"), new byte[100]);
        Files.setLastModifiedTime(oldPart, FileTime.fromMillis(now - Duration.ofMinutes(11).toMillis()));
        Path youngPart = Files.write(day.resolve("b-" + "1".repeat(32) + ".kept.part"), new byte[100]);
        Files.setLastModifiedTime(youngPart, FileTime.fromMillis(now - Duration.ofMinutes(1).toMillis()));
        Map<String, Object> otherVersion = new LinkedHashMap<>(KeptTestKit.INSTANCE);
        otherVersion.put("version", "0.9");
        Map<String, Object> otherOptions = new LinkedHashMap<>(KeptTestKit.INSTANCE);
        otherOptions.put("options", "x");
        Path v = KeptTestKit.image(day, "v", otherVersion, "all", 10, now);
        Path o = KeptTestKit.image(day, "o", otherOptions, "all", 10, now);
        Path tiny = Files.write(day.resolve("t-" + "2".repeat(32) + ".kept"), new byte[10]);
        Path notes = Files.write(day.resolve("notes.txt"), new byte[5]);
        Path good = KeptTestKit.image(day, "g", KeptTestKit.INSTANCE, "all", 10, now - 5000);
        Files.createDirectories(root.resolve("date=2026-01-01"));        // an empty snapshot folder

        KeptDisk disk = new KeptDisk(root, KeptTestKit.INSTANCE, NONE, clock, true);

        assertThat(oldPart).doesNotExist();
        assertThat(youngPart).exists();
        assertThat(v).doesNotExist();
        assertThat(o).doesNotExist();
        assertThat(tiny).doesNotExist();
        assertThat(notes).exists();
        assertThat(good).exists();
        assertThat(root.resolve("date=2026-01-01")).doesNotExist();
        assertThat(disk.files()).isEqualTo(1);
        assertThat(disk.diskBytes()).isEqualTo(Files.size(good));
        assertThat(disk.describe()).containsEntry("otherFilesLeft", 1L);
        assertThat(disk.deleted()).containsEntry("start-part", 1L).containsEntry("start-other-version", 2L).containsEntry("start-unreadable", 1L);
        assertThat(disk.summary()).contains("1 files").contains("removed 1 part files, 2 of another version or options, 1 unreadable")
                .contains("1 other files left");

        disk.sweep();
        assertThat(youngPart).as("not old enough yet").exists();
        clock.advance(Duration.ofMinutes(10));
        disk.sweep();
        assertThat(youngPart).as("the first sweep after the part file passed its age").doesNotExist();
    }

    @Test
    void aSameVersionImageIsMappedOnFindWithNoBuild(@TempDir Path root) throws Exception {
        Path day = Files.createDirectories(root.resolve("date=2026-09-30"));
        KeptDisk disk = new KeptDisk(root, KeptTestKit.INSTANCE, NONE, java.time.Clock.systemUTC(), true);
        assertThat(disk.files()).isZero();
        java.util.Map<com.ash.drishtiplatform.api.engine.Session, KeptTestKit.Of> keys = KeptTestKit.keys();
        com.ash.drishtiplatform.api.engine.Session s = KeptTestKit.session();
        keys.put(s, new KeptTestKit.Of("date=2026-09-30", "v1", "all"));
        KeptImages first = KeptTestKit.images(root, keys, 0);
        first.build(s, "book", KeptTestKit.rows(20));
        first.release(s);
        first.close();
        assertThat(Files.list(day).count()).isEqualTo(1);

        KeptDisk again = new KeptDisk(root, KeptTestKit.INSTANCE, NONE, java.time.Clock.systemUTC(), true);
        assertThat(again.files()).as("adopted").isEqualTo(1);
        assertThat(again.diskBytes()).isPositive();
        KeptImages k = new KeptImages(again, "e", "1.0.0", "d", "o", x -> KeptTestKit.keyed(keys.get(x)), KeptImages.Mapper.JDK, null, null, null);
        assertThat(k.find(s, "book")).isPresent();
        k.close();
    }

    @Test
    void noStartScanDeletesNothing(@TempDir Path root) throws Exception {
        Path day = Files.createDirectories(root.resolve("date=2026-09-30"));
        Path part = Files.write(day.resolve("a-" + "0".repeat(32) + ".kept.part"), new byte[100]);
        Files.setLastModifiedTime(part, FileTime.fromMillis(1000));
        Path tiny = Files.write(day.resolve("t-" + "2".repeat(32) + ".kept"), new byte[10]);
        new KeptDisk(root, KeptTestKit.INSTANCE, NONE, java.time.Clock.systemUTC(), false);
        assertThat(part).exists();
        assertThat(tiny).exists();
    }

    @Test
    void aScratchRowsFileLeftByAHardKillIsRemovedAtStartByItsAge(@TempDir Path root) throws Exception {
        long now = 10_000_000_000L;
        Path day = Files.createDirectories(root.resolve("date=2026-09-30"));
        Path old = Files.write(day.resolve("x-" + "a".repeat(32) + ".kept.0.rows.part"), new byte[100]);
        Files.setLastModifiedTime(old, FileTime.fromMillis(now - Duration.ofMinutes(11).toMillis()));
        Path young = Files.write(day.resolve("x-" + "a".repeat(32) + ".kept.1.rows.part"), new byte[100]);
        Files.setLastModifiedTime(young, FileTime.fromMillis(now - Duration.ofMinutes(1).toMillis()));
        KeptDisk disk = new KeptDisk(root, KeptTestKit.INSTANCE, NONE, new KeptTestKit.Moving(now), true);
        assertThat(old).as("a scratch file is a .part file: the start scan removes it by its age").doesNotExist();
        assertThat(young).exists();
        assertThat(disk.deleted()).containsEntry("start-part", 1L);
    }
}
