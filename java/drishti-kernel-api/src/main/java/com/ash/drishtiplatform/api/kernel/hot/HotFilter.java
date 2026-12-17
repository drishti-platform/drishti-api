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
import java.util.Optional;

/** PREVIEW. Which entries an admin call is about; all empty = all. */
public record HotFilter(Optional<String> module, Optional<String> target, Optional<LocalDate> date, Optional<String> variant) {
    public static final HotFilter ALL = new HotFilter(Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());

    /** Every variant of the date (what an admin delete of a date means). */
    public HotFilter(Optional<String> module, Optional<String> target, Optional<LocalDate> date) {
        this(module, target, date, Optional.empty());
    }

    public HotFilter {
        variant = variant == null ? Optional.empty() : variant;
        module = module == null ? Optional.empty() : module;
        target = target == null ? Optional.empty() : target;
        date = date == null ? Optional.empty() : date;
    }

    public boolean isAll() {
        return module.isEmpty() && target.isEmpty() && date.isEmpty();
    }
}
