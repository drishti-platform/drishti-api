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
package com.ash.drishtiplatform.api;

import java.util.List;

/**
 * What a reader asks of {@link SourcePlugin#bulk}: one kind on one date (as of {@code asOf}), the promoted columns it wants, the
 * vector columns it wants, an optional row filter for the columns and an optional key range for the vectors. PREVIEW (0.12.0).
 *
 * @param kind          the kind (a table)
 * @param asOf          the business date and knowledge time
 * @param columns       document paths read as columns (numbers and texts); may be empty
 * @param vectorColumns vector columns read as vector views; may be empty
 * @param where         rows the columns may be limited to (a source may ignore it and the reader checks each row); may be empty
 * @param range         the keys of a vector shard, or null for the whole date
 */
public record BulkRequest(String kind, AsOf asOf, List<String> columns, List<String> vectorColumns, List<ScanRequest.Filter> where,
        KeyRange range) {
    public BulkRequest {
        columns = columns == null ? List.of() : List.copyOf(columns);
        vectorColumns = vectorColumns == null ? List.of() : List.copyOf(vectorColumns);
        where = where == null ? List.of() : List.copyOf(where);
    }
}
