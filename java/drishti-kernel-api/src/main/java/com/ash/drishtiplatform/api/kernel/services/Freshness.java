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
package com.ash.drishtiplatform.api.kernel.services;

import java.time.Instant;
import java.util.Optional;

/** PREVIEW. How fresh the data of a kind is: what a module reads to mark an answer stale. */
public interface Freshness {

    /**
     * Since when the data of a kind has been behind: the oldest last update among the sources that serve it and are past their
     * {@code stale-after}. Empty when none is stale, or none says.
     */
    Optional<Instant> staleSince(String kind);
}
