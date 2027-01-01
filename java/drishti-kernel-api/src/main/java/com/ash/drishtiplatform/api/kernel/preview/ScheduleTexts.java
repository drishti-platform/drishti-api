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

import java.util.Optional;
import java.util.ServiceLoader;

/**
 * PREVIEW. The server's one schedule reader, as a module asks it whether a schedule text reads: a module never carries a parser of its own.
 * The texts each place accepts are the server's (see {@link JobSchedule} for a job's); a place checks a text in its own dialect so that a
 * refusal has that place's words.
 *
 * <p>The server provides the one implementation through {@link ServiceLoader}; {@link #server()} finds it.
 */
public interface ScheduleTexts {

    /** Which place wrote the text: what it accepts and the words of its refusal. */
    enum Place {
        /** A scheduled report: {@code daily HH:MM}, {@code weekdays HH:MM}, {@code business-days HH:MM}, {@code hourly}, {@code cron <six fields>}. */
        REPORT,
        /** A subscription or an alert: the report texts, {@code weekly mon HH:MM [business]}, {@code monthly 1|last HH:MM [business]}, {@code after-load [kind]}. */
        SUBSCRIPTION,
        /** A dataset's or a table's {@code refresh:}: the subscription texts, {@code daily at HH:MM}, {@code business days HH:MM} and a five-field cron. */
        REFRESH,
        /** A job's {@code cron:} ({@link JobSchedule#text}): a six-field cron line, a macro, and every refresh text but {@code after-load}. */
        JOB
    }

    /**
     * Why {@code text} does not read as a schedule of {@code place}, in that place's words; empty when it reads.
     *
     * @param text the schedule text as written
     * @param place the place that wrote it
     */
    Optional<String> problem(String text, Place place);

    /**
     * The server's schedule reader.
     *
     * @throws IllegalStateException when no server implementation is on the class path (this API used outside the server)
     */
    static ScheduleTexts server() {
        return ServiceLoader.load(ScheduleTexts.class, ScheduleTexts.class.getClassLoader()).findFirst()
                .orElseThrow(() -> new IllegalStateException("no schedule reader: the server provides " + ScheduleTexts.class.getName()));
    }
}
