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
package com.ash.drishtiplatform.api.kernel.preview;

/**
 * What a long action's handler is handed while it runs (the run layer of Drishti Jobs; the Jobs design's {@code JobContext} under its final
 * name). The server records each state change of the run as one row of the run journal and shows it in the read {@code kernel.job-runs}:
 * {@link #step} and {@link #progress} report, {@link #cancelled} asks the handler to stop (cooperative: the run is {@code cancelled} only when
 * the handler has stopped, else it is failed at its timeout), {@link #log} writes to the server log under the run's id.
 *
 * <p>Words are the handler's own and travel to every person who may see the run: never a row value, a masked value, a secret, a file name a
 * person gave or a stack trace. A person-started run is never repeated: no retry, no catch-up. PREVIEW, as {@link ActionContract}.
 */
public interface RunContext {

    /** The run's id ({@code r-} and a sortable random id); empty outside a run. */
    String runId();

    /** The person the run acts as (the starter in this release). */
    String runAs();

    /** Whether someone asked the run to stop: the handler stops at its next safe point and returns. */
    boolean cancelled();

    /** Progress in words with a fraction from 0 to 1 (a negative fraction: unknown, an open bar). */
    void progress(String words, double fraction);

    /** Step {@code n} of {@code of}. */
    void step(int n, int of);

    /** A line for the server log under the run's id (never the journal, never a page). */
    void log(String line);
}
