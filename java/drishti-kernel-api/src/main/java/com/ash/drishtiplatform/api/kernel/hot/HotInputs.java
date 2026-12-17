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

import java.time.LocalDate;
import java.util.Map;

/** PREVIEW. What a build reads: the date, the variant (a currency, a shard; {@code ""} the base book), the day stamps of the target tables (symbolic names) and the builder own parameters. */
public record HotInputs(String target, LocalDate date, String variant, Map<String, String> dayStamps, Map<String, String> parameters) {
    /** The base book of a date (variant {@code ""}). */
    public HotInputs(String target, LocalDate date, Map<String, String> dayStamps, Map<String, String> parameters) {
        this(target, date, "", dayStamps, parameters);
    }

    public HotInputs {
        variant = variant == null ? "" : variant;
        dayStamps = Map.copyOf(dayStamps);
        parameters = Map.copyOf(parameters);
    }
}
