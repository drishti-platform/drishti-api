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
package com.ash.drishtiplatform.api.hot;

import java.io.IOException;
import java.time.LocalDate;
import java.util.concurrent.CompletableFuture;

/**
 * PREVIEW. What a plugin or module may do with the node's hot memory: declare a target, lease a date, ask for a date to be warm. Admin calls are
 * {@code HotMemory} (kernel API) and are never offered to a plugin.
 */
public interface HotAccess {
    /** Declares a target; idempotent for an equal spec. */
    HotTarget register(HotSpec spec);

    /** Any tier: a hot date is a view over the mapped file, a cold date builds a transient entry or reads through. Joins a running build. */
    default HotLease lease(String target, LocalDate date) throws IOException {
        return lease(target, date, "");
    }

    /** As above for one variant of the date (a currency, a shard; {@code ""} the base book). Window, roll, pins and tier are per DATE: variants move together. */
    HotLease lease(String target, LocalDate date, String variant) throws IOException;

    /** Idempotent, single-flight: one build per (target, date, variant); a second caller joins the same future. */
    default CompletableFuture<HotStamp> warm(String target, LocalDate date) {
        return warm(target, date, "");
    }

    /**
     * Builds the entry of one variant of a date ahead of the first question. Idempotent, single-flight: one build per (target, date,
     * variant); a second caller joins the same future.
     *
     * @return the stamp of the built entry, when it is built
     */
    CompletableFuture<HotStamp> warm(String target, LocalDate date, String variant);

    /**
     * What is wrong with the hot memory now, in words (empty: well). A plugin that reads through it adds these lines to its own health, as
     * DEGRADED: the reads still work, cold. Additive (i12 H12).
     */
    default java.util.List<String> problems() {
        return java.util.List.of();
    }
}
