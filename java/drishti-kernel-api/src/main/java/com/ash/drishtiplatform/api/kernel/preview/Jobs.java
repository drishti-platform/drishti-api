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
 * PREVIEW. A module's door to the node's scheduler: it declares, replaces and removes <em>its own</em> jobs and reads them. The instance
 * {@link #of(Kernel)} hands a module is bound to that module: an id outside {@code <module>/…} is refused in words. Running, pausing,
 * resuming, skipping and cancelling are the operators' (the Jobs page, the CLI, the published actions, after the rights check) and are
 * not on this door; history and logs come from the read contract of the run journal. In this release the door is not handed out
 * ({@link JobsSource}): host only.
 */
public interface Jobs {

    /** The module's scheduler door when the kernel has one ({@link JobsSource}). */
    static Optional<Jobs> of(Kernel kernel) {
        return kernel instanceof JobsSource s ? Optional.of(s.jobs()) : Optional.empty();
    }

    /**
     * Registers a job and its target, replacing one of the same id (the next fire follows the new schedule; no catch-up for the old one).
     *
     * @throws IllegalArgumentException a schedule text the server does not read, or an id outside the module; the words say what is accepted
     */
    void register(JobDefinition definition, JobTarget target);

    /** Removes a job's triggers at once; a running run ends as its {@code on-disable} says. Its journal stays. */
    void remove(String job);

    /** The module's jobs on this node, by id. */
    List<JobView> list();

    /** One of the module's jobs. @throws java.util.NoSuchElementException an id not registered by the module */
    JobView show(String job);

    /** The next fire on this node, empty when paused, not active, or not timed. */
    Optional<Instant> next(String job);
}
