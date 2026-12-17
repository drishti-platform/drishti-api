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

import java.time.Instant;
import java.util.List;

/** PREVIEW. UP when every enabled target has its window warm and checked within two intervals; DEGRADED with reasons in words; DOWN only when the hot folder is unusable (reads still go COLD). */
public record HotHealth(Level level, List<String> reasons, Instant checkedAt) {
    public enum Level { UP, DEGRADED, DOWN }

    public HotHealth {
        reasons = List.copyOf(reasons);
    }
}
