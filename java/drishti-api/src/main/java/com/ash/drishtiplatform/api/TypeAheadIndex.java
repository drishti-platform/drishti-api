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
package com.ash.drishtiplatform.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * A source's multi-day type-ahead index as the admin sees it ({@link SourcePlugin#typeAheadIndex()}): which days it keeps, how far a reload
 * is, what the automatic check did, and the reload itself. The index itself (memory and disk tiers, search) is the framework's, not part
 * of this contract.
 */
public interface TypeAheadIndex {

    /** The key of a kind with no business dates. */
    LocalDate UNDATED = LocalDate.MIN;

    /** One day of one kind as the admin page lists it. {@code tier} is heap, disk or none (in the window, not built yet). */
    record DayStatus(String kind, LocalDate day, int ids, String tier, long bytes, Instant builtAt, boolean building, String lastError) {}

    /** How far the current (or last) admin reload is. */
    record ReloadProgress(boolean running, String trigger, int total, int done, String current, Instant startedAt, Instant finishedAt, String error) {}

    /** What Health and Admin show of the automatic check. */
    record AutoCheck(boolean enabled, long everyMillis, Instant lastCheck, Instant nextCheck, Instant lastChange, String lastChangeWhat) {}

    /** Every kind's kept days (and window days not built yet), newest first, with sizes, build time, and any reload error. */
    List<DayStatus> status();

    /** How far the current (or last) admin reload is. */
    ReloadProgress reloadProgress();

    /**
     * Rebuilds days from the source on a background thread: {@code kind} null is every kind, {@code day} null is every kept day of the kind.
     * Each day is read first and swapped in whole, so the old day keeps answering lookups until the new one replaces it; a day that cannot be
     * read keeps its old content and shows the error. One reload runs at a time.
     *
     * @return the number of days queued
     * @throws IllegalStateException when a reload is already running, or this index cannot load days
     * @throws IllegalArgumentException for a kind or day the index does not hold
     */
    int reload(String kind, LocalDate day);

    /** The automatic check's state, for Health and Admin. */
    AutoCheck autoCheckInfo();
}
