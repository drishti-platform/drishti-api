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

import java.util.Locale;

/** PREVIEW. Where a hot date lives now (shown in status and metrics only; never an argument of a read). RESIDENT and MAPPED are one file, two states. */
public enum Tier {
    /** Mapped read-only, pre-touched and, where the OS allows, locked in RAM. */
    RESIDENT,
    /** Mapped read-only; the OS keeps or drops the pages. */
    MAPPED,
    /** No file kept: read through the lake. */
    COLD;

    /** The tier named by an admin (case-insensitive); COLD is not a target of pin or schedule. */
    public static Tier parse(String s) {
        return valueOf(s.trim().toUpperCase(Locale.ROOT));
    }
}
