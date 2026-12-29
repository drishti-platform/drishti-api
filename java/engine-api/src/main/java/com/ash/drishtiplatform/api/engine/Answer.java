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
 * An engine's answer. {@code tables}: one per output answered, in the order asked. {@code COMPLETE}: missing is empty.
 * {@code NOT_FOUND}: tables is empty. {@code findings} (engine API 0.1.12, optional, empty for none): what the engine's intake found wrong
 * in its inputs, for the server's data quality (specification 19.10). Build one with {@link Answers}.
 */
public record Answer(Status status, List<Table> tables, List<Missing> missing, Stamp stamp, List<String> notes, List<Finding> findings) {

    public Answer {
        tables = List.copyOf(tables == null ? List.of() : tables);
        missing = List.copyOf(missing == null ? List.of() : missing);
        notes = List.copyOf(notes == null ? List.of() : notes);
        findings = List.copyOf(findings == null ? List.of() : findings);
    }

    /** An answer without findings (every answer before engine API 0.1.12). */
    public Answer(Status status, List<Table> tables, List<Missing> missing, Stamp stamp, List<String> notes) {
        this(status, tables, missing, stamp, notes, List.of());
    }

    /** The table of {@code output}, or null when the answer has none. */
    public Table table(String output) {
        return tables.stream().filter(t -> t.schema().name().equals(output)).findFirst().orElse(null);
    }
}
