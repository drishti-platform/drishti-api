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
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Eviction is least recently used (specification 18 rule 8), not hash order: the image used longest ago goes first. */
class KeptImagesLruTest {

    @Test
    void theLeastRecentlyUsedImageGoesFirstWhateverTheHashOrder(@TempDir Path tmp) throws Exception {
        for (int round = 0; round < 20; round++) {
            Path measure = Files.createDirectories(tmp.resolve("m" + round));
            Session probe = KeptTestKit.session();
            Map<Session, KeptTestKit.Of> pk = KeptTestKit.keys();
            pk.put(probe, new KeptTestKit.Of("date=2026-09-30", "v1", "all"));
            KeptImages m = KeptTestKit.images(measure, pk, 0);
            m.build(probe, "n" + round + "x", KeptTestKit.rows(500));
            long one = KeptTestKit.size(KeptTestKit.kept(measure).get(0));
            m.close();

            Path root = Files.createDirectories(tmp.resolve("r" + round));
            Map<Session, KeptTestKit.Of> keys = KeptTestKit.keys();
            Session hold = KeptTestKit.session();
            keys.put(hold, new KeptTestKit.Of("date=2026-09-30", "v1", "all"));
            KeptImages k = KeptTestKit.images(root, keys, 2 * one + one / 2);
            String a = "n" + round + "a";
            String b = "n" + round + "b";
            String c = "n" + round + "c";
            for (String n : List.of(a, b, c)) {
                k.build(hold, n, KeptTestKit.rows(500));
            }
            for (String n : List.of(b, a, c)) {                           // used in this order: b longest ago
                Thread.sleep(4);
                k.find(hold, n).orElseThrow();
            }
            k.release(hold);                                            // nothing leased now: three images over the limit of two and a half
            assertThat(KeptTestKit.kept(root)).as("round %d", round).hasSize(2);
            assertThat(KeptTestKit.kept(root).stream().map(p -> p.getFileName().toString()))
                    .as("round %d: b was used longest ago", round).noneMatch(f -> f.startsWith(b + "-")).anyMatch(f -> f.startsWith(a + "-"))
                    .anyMatch(f -> f.startsWith(c + "-"));
            k.close();
        }
    }
}
