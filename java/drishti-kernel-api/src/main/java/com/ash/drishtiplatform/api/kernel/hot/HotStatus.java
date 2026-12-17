/*
 * Project Drishti · Any data. Any domain. One grammar.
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
package com.ash.drishtiplatform.api.kernel.hot;

import com.ash.drishtiplatform.api.hot.HotStamp;
import com.ash.drishtiplatform.api.hot.Tier;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** PREVIEW. The status of the hot entries now (admin only: file names reveal targets and dates). */
public record HotStatus(String residentMode, List<Entry> entries, List<Target> targets, long residentBytes, long mappedBytes, long diskBytes) {
    public HotStatus {
        entries = List.copyOf(entries);
        targets = List.copyOf(targets);
    }

    /** One entry. {@code state} is one of BUILDING, MAPPED, RESIDENT, CLOSING, ON_DISK, DELETED. */
    public record Entry(String module, String target, LocalDate date, String variant, String state, Tier tier, boolean pinned, long bytes, int leases,
            boolean deletePending, HotStamp stamp, String file) {
    }

    /** One target: its warm-up progress ("warmed x of N") and the last error in words. */
    public record Target(String module, String target, int warmed, int wanted, Optional<LocalDate> inWork, Optional<Instant> lastStart,
            Optional<Instant> lastFinish, Optional<String> lastError) {
    }
}
