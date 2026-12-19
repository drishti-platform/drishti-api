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

/**
 * PREVIEW. The status of the hot entries now (admin only: file names reveal targets and dates). {@code residentNote}: why {@code residentMode} is the
 * one in force when it is not the first choice ({@code auto} using touch because the page lock cannot be used); a note, not a fault.
 */
public record HotStatus(String residentMode, List<Entry> entries, List<Target> targets, long residentBytes, long mappedBytes, long diskBytes,
        Optional<String> residentNote) {
    public HotStatus {
        entries = List.copyOf(entries);
        targets = List.copyOf(targets);
    }

    /** A status with no note on the resident mode. */
    public HotStatus(String residentMode, List<Entry> entries, List<Target> targets, long residentBytes, long mappedBytes, long diskBytes) {
        this(residentMode, entries, targets, residentBytes, mappedBytes, diskBytes, Optional.empty());
    }

    /**
     * One entry. {@code state} is one of BUILDING, MAPPED, RESIDENT, CLOSING, ON_DISK, DELETED. {@code readers} the reader scopes holding the
     * entry's book now ({@code api.hot.HotScope}), {@code oldestReader} the oldest one's scope name ({@code ""} when none) and
     * {@code oldestReaderMillis} its age: a reader with no clear end is shown here, never acted on by a clock (i12 H8-4).
     */
    public record Entry(String module, String target, LocalDate date, String variant, String state, Tier tier, boolean pinned, long bytes, int leases,
            boolean deletePending, HotStamp stamp, String file, int readers, String oldestReader, long oldestReaderMillis) {

        /** An entry with no reader scope on it. */
        public Entry(String module, String target, LocalDate date, String variant, String state, Tier tier, boolean pinned, long bytes, int leases,
                boolean deletePending, HotStamp stamp, String file) {
            this(module, target, date, variant, state, tier, pinned, bytes, leases, deletePending, stamp, file, 0, "", 0);
        }
    }

    /** One target: its warm-up progress ("warmed x of N") and the last error in words. */
    public record Target(String module, String target, int warmed, int wanted, Optional<LocalDate> inWork, Optional<Instant> lastStart,
            Optional<Instant> lastFinish, Optional<String> lastError) {
    }
}
