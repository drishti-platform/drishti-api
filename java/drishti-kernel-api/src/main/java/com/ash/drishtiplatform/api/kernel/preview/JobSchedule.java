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

import java.time.Duration;
import java.time.ZoneId;

/**
 * PREVIEW. When a job fires, by the clock: exactly one of {@code text} and {@code every}, or neither for a job started only by events or by
 * a person. {@code text} is any spelling the server's one schedule parser reads for jobs: a six-field cron line, a bare five-field cron,
 * {@code daily [at] HH:MM}, {@code weekdays HH:MM}, {@code business-days HH:MM}, {@code weekly mon HH:MM [business]},
 * {@code monthly 1|last HH:MM [business]}, {@code hourly}, {@code cron <six fields>}. In {@code module.yaml} it is written {@code cron:}.
 *
 * <p>Time rules: {@code text} is evaluated in {@code zone}. For a fixed-time line (one whose hours do not cover the whole day), a local
 * time that does not exist on the day clocks go forward fires once at the same time shifted by the gap, and a local time that occurs
 * twice on the day clocks go back fires once, at its first occurrence. A line whose hours cover the whole day (hourly, every few minutes)
 * keeps its elapsed spacing. {@code every} is elapsed time and ignores zones.
 *
 * @param text the schedule text as written, or null
 * @param zone the zone {@code text} is read in; null = the site's business zone
 * @param every a fixed period between fires (elapsed), or null
 * @param first with {@code every}: the delay from registration to the first fire; null = one period
 * @param fixedRate with {@code every}: periods measured from fire to fire; false = from the end of one run to the next fire
 * @param days {@code business} to fire on business days only, or null
 * @param calendar the holiday calendar for {@code days: business}; null = the site's
 */
public record JobSchedule(String text, ZoneId zone, Duration every, Duration first, boolean fixedRate, String days, String calendar) {

    public JobSchedule {
        text = text == null || text.isBlank() ? null : text.trim();
        if (text != null && every != null) {
            throw new IllegalArgumentException("a job's schedule is a cron text or an every, not both");
        }
        if (every != null && (every.isNegative() || every.isZero())) {
            throw new IllegalArgumentException("a job's every must be longer than zero, not " + every);
        }
        if (every == null && (first != null || fixedRate)) {
            throw new IllegalArgumentException("a job's first and fixed-rate go with an every, not with a cron text or no clock");
        }
        if (first != null && first.isNegative()) {
            throw new IllegalArgumentException("a job's first delay is zero or more, not " + first);
        }
        if (days != null && !days.isBlank() && !"business".equals(days.trim())) {
            throw new IllegalArgumentException("a job's days is business or nothing, not '" + days + "'");
        }
        days = days == null || days.isBlank() ? null : days.trim();
    }

    /** A schedule text in a zone (null zone = the site's business zone). */
    public static JobSchedule at(String text, ZoneId zone) {
        return new JobSchedule(text, zone, null, null, false, null, null);
    }

    /** A fixed period, the first fire one period after registration, measured from the end of each run. */
    public static JobSchedule every(Duration period) {
        return new JobSchedule(null, null, period, null, false, null, null);
    }

    /** A fixed period with its first delay and rate. */
    public static JobSchedule every(Duration period, Duration first, boolean fixedRate) {
        return new JobSchedule(null, null, period, first, fixedRate, null, null);
    }

    /** No clock: events and people only. */
    public static JobSchedule none() {
        return new JobSchedule(null, null, null, null, false, null, null);
    }

    /** The same schedule on business days only, in a calendar (null = the site's). */
    public JobSchedule businessDays(String calendarName) {
        return new JobSchedule(text, zone, every, first, fixedRate, "business", calendarName);
    }

    /** Whether the clock starts this job at all. */
    public boolean timed() {
        return text != null || every != null;
    }
}
