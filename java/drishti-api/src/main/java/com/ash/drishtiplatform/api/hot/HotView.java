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
package com.ash.drishtiplatform.api.hot;

import java.io.Closeable;

/** PREVIEW. What a builder opens over a mapped file: columns, vectors, a module matrix. Read-only; closed by the service when the entry is unmapped, never by a reader. */
public interface HotView extends Closeable {
    /** Releases what the view holds; the entry itself stays with its lease. */
    @Override
    void close();

    /**
     * As {@link #close}, then runs {@code afterUnmap} once nothing reads the view any more: at once for a view that unmaps on close, or
     * when the last reader leaves for a view that defers (the service releases the file's mappings from it, never under a reader).
     */
    default void closeThen(Runnable afterUnmap) {
        close();
        afterUnmap.run();
    }

    /**
     * What this view cannot serve from the mapped file, in words (for example a column with a buffer over one mapping, which is read cold);
     * the hot memory shows it in status and health. Default: nothing.
     */
    default java.util.List<String> coldNotes() {
        return java.util.List.of();
    }
}
