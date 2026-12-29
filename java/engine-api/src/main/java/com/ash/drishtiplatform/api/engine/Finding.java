/*
 * Drishti Engine · engines by contract, proven with a JDK only.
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
package com.ash.drishtiplatform.api.engine;

import java.util.List;

/**
 * What an engine's intake found wrong in its input on a business date (specification 19.10, engine API 0.1.12): rows it refused or left
 * out, by reason. The host hands each finding to the server's data quality (a result of source {@code engine}); the engine's own refusal
 * rules are unchanged. Facts about the load, never rows: {@code sampleKeys} holds at most 20 keys, and the host shows them only through
 * the reader's own row rules and masks.
 *
 * @param kind       the input kind the finding is about ({@code pnl-vector})
 * @param date       the business date, ISO ({@code 2026-12-24}); null: the answer's snapshot date
 * @param rule       a stable name of the reason ({@code vector-length}, {@code unknown-book})
 * @param onFail     {@code warn} (the default when null or blank) or {@code hold}
 * @param checked    rows looked at
 * @param failing    rows that failed the reason
 * @param words      one sentence in the engine's words
 * @param sampleKeys up to 20 keys of failing rows (more are cut)
 */
public record Finding(String kind, String date, String rule, String onFail, long checked, long failing, String words, List<String> sampleKeys) {

    /** The most sample keys a finding carries. */
    public static final int MAX_KEYS = 20;

    public Finding {
        if (kind == null || kind.isBlank() || rule == null || rule.isBlank()) {
            throw new IllegalArgumentException("a finding names its kind and its rule");
        }
        onFail = "hold".equals(onFail) ? "hold" : "warn";
        checked = Math.max(0, checked);
        failing = Math.max(0, failing);
        words = words == null ? "" : words;
        List<String> k = sampleKeys == null ? List.of() : sampleKeys.stream().filter(s -> s != null).toList();
        sampleKeys = List.copyOf(k.size() > MAX_KEYS ? k.subList(0, MAX_KEYS) : k);
    }
}
