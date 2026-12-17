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

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * PREVIEW. The one hot-memory service of a server node (docs: i12 hybrid memory design). A module declares a target; queries lease a date and
 * never see the tier. Admin calls (pin, unpin, schedule, delete) need the admin role at the HTTP edge and are audited by the server.
 */
public interface HotMemory {
    /** Declares a target; idempotent for an equal spec. */
    HotTarget register(HotSpec spec);

    /** Any tier: a hot date is a view over the mapped file, a cold date builds a transient entry or reads through. Joins a running build. */
    default HotLease lease(String target, LocalDate date) throws IOException {
        return lease(target, date, "");
    }

    /** As above for one variant of the date (a currency, a shard; {@code ""} the base book). Window, roll, pins and tier are per DATE: variants move together. */
    HotLease lease(String target, LocalDate date, String variant) throws IOException;

    /** Idempotent, single-flight: one build per (target, date); a second caller joins the same future. */
    default CompletableFuture<HotStamp> warm(String target, LocalDate date) {
        return warm(target, date, "");
    }

    CompletableFuture<HotStamp> warm(String target, LocalDate date, String variant);

    HotStatus status(HotFilter filter);

    /** RESIDENT or MAPPED; exempt from the roll and from clean-up. */
    void pin(String target, LocalDate date, Tier tier);

    void unpin(String target, LocalDate date);

    /** Loads (target, date) into {@code tier} at {@code at} (a month-end, a regulator date). */
    ScheduleId schedule(String target, LocalDate date, Tier tier, Instant at);

    List<ScheduleId> schedules();

    /** A date with no variant in the filter takes every variant. A leased entry is marked and removed on release. Never touches anything outside the hot folder. */
    DeleteResult delete(HotFilter filter);

    HotHealth health();
}
