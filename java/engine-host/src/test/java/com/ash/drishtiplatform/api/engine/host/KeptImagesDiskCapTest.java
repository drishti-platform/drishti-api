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

import com.ash.drishtiplatform.api.engine.Session;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The byte limit counts bytes on disk, mapped or not (specification 18 rule 8): files left by an earlier run count and are deleted, oldest first. */
class KeptImagesDiskCapTest {

    @Test
    void filesOfAPreviousRunCountAgainstTheCapAndTheOldestGoes(@TempDir Path tmp) throws Exception {
        Path root = Files.createDirectories(tmp.resolve("images"));
        Map<Session, KeptTestKit.Of> keys = KeptTestKit.keys();
        Session s = KeptTestKit.session();
        keys.put(s, new KeptTestKit.Of("date=2026-09-30", "v1", "all"));
        KeptImages first = KeptTestKit.images(root, keys, 0);
        first.build(s, "one", KeptTestKit.rows(500));
        Thread.sleep(1100);                                              // file times are in whole seconds on some file systems
        first.build(s, "two", KeptTestKit.rows(500));
        long each = KeptTestKit.size(KeptTestKit.kept(root).get(0));
        first.release(s);
        first.close();                                                  // two files on disk, nothing mapped: "a previous run"
        assertThat(KeptTestKit.kept(root)).hasSize(2);

        Session t = KeptTestKit.session();
        keys.put(t, new KeptTestKit.Of("date=2026-09-30", "v1", "all"));
        KeptImages next = KeptTestKit.images(root, keys, 2 * each + each / 2);
        next.build(t, "three", KeptTestKit.rows(500));
        assertThat(KeptTestKit.kept(root)).as("a third image over a cap of two and a half: the oldest file goes").hasSize(2);
        assertThat(KeptTestKit.kept(root).stream().map(p -> p.getFileName().toString())).noneMatch(f -> f.startsWith("one-"));
        next.close();
    }

    @Test
    void aPinnedImageIsNeverDeletedEvenOverTheCap(@TempDir Path root) throws Exception {
        Map<Session, KeptTestKit.Of> keys = KeptTestKit.keys();
        Session s = KeptTestKit.session();
        keys.put(s, new KeptTestKit.Of("date=2026-09-30", "v1", "all"));
        KeptImages k = KeptTestKit.images(root, keys, 1);
        k.build(s, "book", KeptTestKit.rows(50));
        k.close();                                                      // leased by s: pinned
        assertThat(KeptTestKit.kept(root)).hasSize(1);
        k.release(s);
        assertThat(KeptTestKit.kept(root)).as("unpinned after close keeps its file").hasSize(1);
    }
}
