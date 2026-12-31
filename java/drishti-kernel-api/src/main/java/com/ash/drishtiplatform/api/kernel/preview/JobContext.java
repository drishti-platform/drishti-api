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

import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

/**
 * PREVIEW. What a {@link JobTarget} is handed for one run: the run layer's {@link RunContext} (id, identity, cancel, progress, step, log)
 * and what is particular to a scheduled job. One context per run, never shared between runs. {@link #runAs()} is the job's own identity,
 * whoever pressed Run now (that person is in the journal, not here); {@link #cancelled()} is also true once the run's timeout has passed.
 */
public interface JobContext extends RunContext {

    /** The job's full name, {@code <module>/<job>}. */
    String job();

    /** The fire this run stands for: the schedule's instant for {@code schedule} and {@code catch-up}, the start time otherwise. */
    Instant scheduledFor();

    /** The business date in force at {@link #scheduledFor()} (the site calendar and the server's business date). */
    LocalDate businessDate();

    /** Why the run started: {@code schedule}, {@code event}, {@code admin}, {@code retry} or {@code catch-up}. */
    String trigger();

    /** The declared parameters ({@code target.with}), read-only; never secret. */
    Map<String, Object> parameters();
}
