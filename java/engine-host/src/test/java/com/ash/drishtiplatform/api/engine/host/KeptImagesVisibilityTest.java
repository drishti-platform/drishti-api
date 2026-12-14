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
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Supersession is by snapshot, name and visibility: one viewer's image never supersedes another viewer's (per-viewer isolation). */
class KeptImagesVisibilityTest {

    @Test
    void aViewersBuildLeavesAnotherViewersImageOfTheSameDateAlone(@TempDir Path root) throws Exception {
        Map<Session, KeptTestKit.Of> keys = KeptTestKit.keys();
        Session a = KeptTestKit.session();
        Session b = KeptTestKit.session();
        keys.put(a, new KeptTestKit.Of("date=2026-09-30", "v1", "sigA"));
        keys.put(b, new KeptTestKit.Of("date=2026-09-30", "v1", "sigB"));
        KeptImages k = KeptTestKit.images(root, keys, 0);
        AtomicInteger builds = new AtomicInteger();
        k.build(a, "book", w -> { builds.incrementAndGet(); KeptTestKit.rows(10).write(w); });
        k.release(a);
        k.build(b, "book", w -> { builds.incrementAndGet(); KeptTestKit.rows(10).write(w); });
        assertThat(KeptTestKit.kept(root)).as("both viewers' files stay").hasSize(2);
        assertThat(k.list()).hasSize(2).allMatch(KeptImages.Listed::current);
        k.find(a, "book").orElseThrow();
        assertThat(builds.get()).as("A finds its image again: no second build").isEqualTo(1 + 1);
        k.close();
    }

    @Test
    void aNewerImageOfTheSameViewerSupersedesTheOlderOnceUnleased(@TempDir Path root) throws Exception {
        Map<Session, KeptTestKit.Of> keys = KeptTestKit.keys();
        Session a1 = KeptTestKit.session();
        Session a2 = KeptTestKit.session();
        keys.put(a1, new KeptTestKit.Of("date=2026-09-30", "v1", "sigA"));
        keys.put(a2, new KeptTestKit.Of("date=2026-09-30", "v2", "sigA"));
        KeptImages k = KeptTestKit.images(root, keys, 0);
        k.build(a1, "book", KeptTestKit.rows(10));
        k.build(a2, "book", KeptTestKit.rows(10));
        assertThat(KeptTestKit.kept(root)).hasSize(2);                  // a1 still leases the older one
        k.release(a1);
        assertThat(KeptTestKit.kept(root)).as("the older image of the same group is deleted once unleased").hasSize(1);
        k.close();
    }
}
