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

import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;

/**
 * PREVIEW. A target a module or the plugin declares.
 *
 * @param target        the unique target name (for example {@code var})
 * @param module        the owning module (a folder name under the hot dir)
 * @param tables        symbolic table names (lake independent of packs)
 * @param builder       builds and opens its files
 * @param residentDates K override, or empty for the server setting
 * @param windowDates   N override, or empty
 * @param warmAtStart   warm the window once after start (reusing files whose digest matches)
 */
public record HotSpec(String target, String module, List<String> tables, HotBuilder builder, OptionalInt residentDates,
        OptionalInt windowDates, boolean warmAtStart) {
    public HotSpec {
        Objects.requireNonNull(target);
        Objects.requireNonNull(module);
        Objects.requireNonNull(builder);
        tables = List.copyOf(tables);
        if (!target.matches("[a-z0-9][a-z0-9._-]*") || !module.matches("[a-z0-9][a-z0-9._-]*")) {
            throw new IllegalArgumentException("a target and a module are lower-case names (letters, digits, dot, dash): " + module + "/" + target);
        }
    }
}
