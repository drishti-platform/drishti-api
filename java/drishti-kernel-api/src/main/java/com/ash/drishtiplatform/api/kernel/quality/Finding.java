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
package com.ash.drishtiplatform.api.kernel.quality;

import java.time.LocalDate;
import java.util.List;

/**
 * What a module's intake found wrong in a kind's rows on a business date (kernel API 1.2): one finding per reason, with counts and at most
 * 20 sample keys. Facts about the load, never rows: the server shows sample keys only through the reader's own row rules and masks.
 *
 * @param kind       the kind ({@code pnl-vector})
 * @param date       the business date
 * @param rule       a stable name of the reason ({@code vector-length})
 * @param onFail     {@code warn} (the default) or {@code hold}
 * @param checked    rows looked at
 * @param failing    rows that failed
 * @param words      one sentence in the module's words
 * @param sampleKeys up to 20 keys of failing rows (more are cut)
 */
public record Finding(String kind, LocalDate date, String rule, String onFail, long checked, long failing, String words, List<String> sampleKeys) {

    /** The most sample keys a finding carries. */
    public static final int MAX_KEYS = 20;

    public Finding {
        if (kind == null || kind.isBlank() || rule == null || rule.isBlank() || date == null) {
            throw new IllegalArgumentException("a finding names its kind, business date and rule");
        }
        onFail = "hold".equals(onFail) ? "hold" : "warn";
        checked = Math.max(0, checked);
        failing = Math.max(0, failing);
        words = words == null ? "" : words;
        List<String> k = sampleKeys == null ? List.of() : sampleKeys.stream().filter(s -> s != null).toList();
        sampleKeys = List.copyOf(k.size() > MAX_KEYS ? k.subList(0, MAX_KEYS) : k);
    }
}
