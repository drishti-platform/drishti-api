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

import com.ash.drishtiplatform.api.hot.HotStamp;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The file a source holds one hot date of a kind in, for a reader that maps it itself ({@link SourcePlugin#hotFile}); held until
 * {@link #close}. The file holds every row and field of the kind on the date, asked for or not: whoever passes it on checks the reader's
 * access against all of {@link #paths}. PREVIEW (0.12.0).
 *
 * @param file         the file
 * @param numbers      the document paths it holds as numbers
 * @param texts        the document paths it holds as texts
 * @param vectors      the vector columns it holds
 * @param rows         its rows
 * @param businessDate the date the rows are of
 * @param stamp        the truth about the answer, or null
 * @param release      what {@link #close()} runs once
 */
public record HotFile(Path file, Set<String> numbers, Set<String> texts, Set<String> vectors, long rows, LocalDate businessDate, HotStamp stamp,
        Runnable release) implements AutoCloseable {

    public HotFile {
        numbers = Set.copyOf(numbers);
        texts = Set.copyOf(texts);
        vectors = Set.copyOf(vectors);
        Runnable once = release;
        AtomicBoolean done = new AtomicBoolean();
        release = () -> {
            if (once != null && done.compareAndSet(false, true)) {
                once.run();
            }
        };
    }

    /** Every document path the file holds. */
    public Set<String> paths() {
        Set<String> all = new java.util.LinkedHashSet<>(numbers);
        all.addAll(texts);
        all.addAll(vectors);
        return all;
    }

    /** Releases the hold; idempotent. */
    @Override
    public void close() {
        release.run();
    }
}
