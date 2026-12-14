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

import java.util.Map;
import java.util.regex.Pattern;

/**
 * One function of the catalogue as a caller sees it (specification 19.8, engine API 0.1.6).
 *
 * @param ref {@code owner/name@version}, for example {@code compute-demo/path-sum@1} or {@code vector-stats/row-mad@1.0}
 * @param owner the pack or engine id
 * @param inputs the input tables by name (empty for a scalar function)
 * @param params parameter names and their type words ({@code float64}, {@code int64}, {@code bool}, {@code utf8})
 * @param output the result table's schema; null for a scalar function
 * @param result {@code table}, or one of {@code int}, {@code long}, {@code double}, {@code boolean}, {@code String}, {@code double[]}
 * @param reason why the function is OFF; null when it is available
 */
public record FunctionInfo(String ref, String owner, String title, String description, Map<String, TableSchema> inputs,
        Map<String, String> params, TableSchema output, String result, boolean mergeable, boolean pure, State state, String reason) {

    /** The reference format: an owner and a name, then {@code @} and a version. */
    public static final Pattern REF = Pattern.compile("^[a-z0-9][a-z0-9-]*(/[a-z0-9][a-z0-9-]*)+@[0-9]+(\\.[0-9]+)*$");

    /** Whether a call can run now. */
    public enum State { AVAILABLE, OFF }

    public FunctionInfo {
        if (ref == null || !REF.matcher(ref).matches()) {
            throw new IllegalArgumentException("the function reference \"" + ref + "\" is not owner/name@version");
        }
        inputs = Map.copyOf(inputs == null ? Map.of() : inputs);
        params = Map.copyOf(params == null ? Map.of() : params);
        state = state == null ? State.AVAILABLE : state;
    }
}
