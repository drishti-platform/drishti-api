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

import java.io.IOException;
import java.nio.file.Path;

/** PREVIEW. Builds and opens one kind of hot file (source entries: the plugin Arrow builder; derived entries: a module file such as VaR). */
public interface HotBuilder {
    /**
     * The variants of a date warm-up builds besides the base book (for example a currency or a shard); others are built on their first lease.
     * A variant is {@code [a-z0-9-]{1,32}}; {@code ""} is the base book and is always built.
     */
    default java.util.List<String> variants(java.time.LocalDate date) {
        return java.util.List.of("");
    }

    /** The file format id, for example {@code arrow-day-1} or {@code DRSHVAR1}. */
    String formatId();

    /** A digest of the day stamps of the tables and the builder own parameters: the same digest means the same bytes. */
    String inputsDigest(HotInputs inputs);

    /** Writes the file to {@code out} (a temporary path; the service fsyncs and renames it). */
    void build(HotInputs inputs, Path out) throws IOException;

    /** Opens a finished file through the mapper; no heap copy of bulk data. */
    HotView open(Path file, HotMapper mapper) throws IOException;
}
