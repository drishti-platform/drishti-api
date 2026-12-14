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
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 1,000,000 find + lease + release of one mapped image: nanoseconds per operation, printed as {@code kept-lease-ns-per-op=}. The lane runs
 * it against the base and the branch (the least-recently-used stamp and the disk's {@code used} must cost at most 10% more).
 */
@Tag("load")
class KeptLeaseBench {

    @Test
    void findLeaseAndReleaseOfOneMappedImage(@TempDir Path root) throws Exception {
        Map<Session, KeptTestKit.Of> keys = KeptTestKit.keys();
        Session s = KeptTestKit.session();
        keys.put(s, new KeptTestKit.Of("date=2026-09-30", "v1", "all"));
        KeptImages k = KeptTestKit.images(root, keys, 0);
        k.build(s, "book", KeptTestKit.rows(100));
        for (int i = 0; i < 200_000; i++) {
            k.find(s, "book");
            k.release(s);
        }
        long best = Long.MAX_VALUE;
        for (int round = 0; round < 5; round++) {
            long t0 = System.nanoTime();
            for (int i = 0; i < 1_000_000; i++) {
                k.find(s, "book").orElseThrow();
                k.release(s);
            }
            best = Math.min(best, (System.nanoTime() - t0) / 1_000_000);
        }
        System.out.println("kept-lease-ns-per-op=" + best);
        assertThat(best).as("a sanity bound, not the limit").isLessThan(20_000);
        k.close();
    }
}
