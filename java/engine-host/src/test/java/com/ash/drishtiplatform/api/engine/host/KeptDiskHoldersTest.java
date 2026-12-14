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
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A file an older generation still holds (closed, pinned) is never deleted by the next generation; it goes after its reader releases. */
class KeptDiskHoldersTest {

    @Test
    void aPinnedFileOfAnOlderGenerationIsNeverDeletedUntilItsReaderReleases(@TempDir Path root) throws Exception {
        KeptDisk disk = new KeptDisk(root, KeptTestKit.INSTANCE, new KeptDisk.Settings(1, 0, Duration.ofMinutes(10)), Clock.systemUTC(), true);
        Map<Session, KeptTestKit.Of> keys = KeptTestKit.keys();
        Session s = KeptTestKit.session();
        keys.put(s, new KeptTestKit.Of("date=2026-09-30", "v1", "all"));
        KeptImages old = new KeptImages(disk, "e", "1.0.0", "d", "o", x -> KeptTestKit.keyed(keys.get(x)), KeptImages.Mapper.JDK, null, null, null);
        old.build(s, "book", KeptTestKit.rows(50));
        old.close();                                                    // s still leases it: pinned
        assertThat(KeptTestKit.kept(root)).hasSize(1);

        Session t = KeptTestKit.session();
        keys.put(t, new KeptTestKit.Of("date=2026-09-30", "v2", "all"));
        KeptImages next = new KeptImages(disk, "e", "1.0.0", "d", "o", x -> KeptTestKit.keyed(keys.get(x)), KeptImages.Mapper.JDK, null, null, null);
        next.build(t, "book", KeptTestKit.rows(50));                   // the cap is 1 byte, a newer image of the same group exists
        assertThat(KeptTestKit.kept(root)).as("the pinned file stays; the leased new one stays").hasSize(2);
        old.release(s);
        assertThat(KeptTestKit.kept(root)).as("unpinned, still counted: the next sweep decides").hasSize(2);
        next.release(t);
        assertThat(KeptTestKit.kept(root)).as("both unheld now: the cap of 1 byte deletes them").isEmpty();
        next.close();
    }
}
