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
 * The result of {@link SourcePlugin#scan}: pull batches until {@link #next} returns null, then close. One scan is used by one thread.
 * {@link #warnings} lists anything the caller should show (a day with unreadable lines); it is read after the last batch.
 */
public interface ArrowScan extends AutoCloseable {

    /** The next batch, or null when there are no more. */
    ColumnBatch next() throws Exception;

    /** What the caller should show once the scan is done (a day with unreadable lines); empty by default. */
    default List<String> warnings() {
        return List.of();
    }

    /** Releases what the scan holds (files, connections); nothing by default. */
    @Override
    default void close() {
    }
}
