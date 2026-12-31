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

import com.ash.drishtiplatform.api.kernel.services.Kernel;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * PREVIEW. The one scheduler of a Drishti node: modules and the host register jobs, people list, run, pause and resume them. Every action
 * is one audit event (who, node, reason) and one journal row; the REST routes, the CLI and the published contracts call these methods and
 * nothing else. A module reaches it with {@link #of(Kernel)}; the frozen {@code services.Kernel} never names this type.
 */
public interface Jobs {

    /** The kernel's scheduler when it has one ({@link JobsSource}). */
    static Optional<Jobs> of(Kernel kernel) {
        return kernel instanceof JobsSource s ? Optional.of(s.jobs()) : Optional.empty();
    }

    /**
     * Registers a job and its target, replacing one of the same id (the next fire follows the new schedule; no catch-up for the old one).
     *
     * @throws IllegalArgumentException a schedule text the server does not read, or a site narrowing that widens; the words say what is accepted
     */
    void register(JobDefinition definition, JobTarget target);

    /** Removes a job's triggers at once; a running run ends as its {@code on-disable} says. Its journal stays. */
    void remove(String job);

    /** Every job registered on this node, by module then id. */
    List<JobView> list();

    /** One job. @throws java.util.NoSuchElementException an id not registered */
    JobView show(String job);

    /** The next fire on this node, empty when paused, not active, or not timed. */
    Optional<Instant> next(String job);

    /**
     * Starts a run now (trigger {@code admin}), as the job's identity; {@code by} is recorded. Never retried, never caught up.
     *
     * @return the run's id; a refused start returns the id of a run journalled {@code refused} with the words
     */
    String runNow(String job, String by, String reason);

    /** Pauses the clock and event starts of a job (kept in the switches ledger; survives a restart). A running run goes on. */
    void pause(String job, String by, String reason);

    /** Resumes a paused job from its next fire on the clock (no catch-up for fires missed while paused). */
    void resume(String job, String by, String reason);

    /** Skips the next clock fire only (journalled {@code skipped}). */
    void skipNext(String job, String by, String reason);

    /** Asks a running run to stop. @return whether a run of that id was running */
    boolean cancel(String runId, String by, String reason);
}
