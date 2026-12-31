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
 * PREVIEW. When a job fires, by the clock: exactly one of {@code cron} and {@code every}, or neither for a job started only by events or by
 * a person. The server's one schedule parser reads every spelling the server accepts ({@code daily 07:00}, {@code business-days 18:30},
 * {@code weekly mon 07:30}, {@code monthly last 18:00 business}, {@code hourly}, a six-field or bare five-field cron) into this record.
 *
 * <p>Time rules: {@code cron} is evaluated in {@code zone}; a local time that does not exist on the day clocks go forward fires once at the
 * next valid instant, and a local time that occurs twice on the day clocks go back fires once, at its first occurrence. {@code every} is
 * elapsed time and ignores zones.
 *
 * @param cron the schedule text as written (any accepted spelling), or null
 * @param zone the zone {@code cron} is read in; null = the site's business zone
 * @param every a fixed period between fires (elapsed), or null
 * @param days {@code business} to fire on business days only (a non-business day moves to the next for weekly and monthly texts), or null
 * @param calendar the holiday calendar for {@code days: business}; null = the site's
 */
public record JobSchedule(String cron, ZoneId zone, Duration every, String days, String calendar) {

    public JobSchedule {
        cron = cron == null || cron.isBlank() ? null : cron.trim();
        if (cron != null && every != null) {
            throw new IllegalArgumentException("a job's schedule is a cron text or an every, not both");
        }
        if (every != null && (every.isNegative() || every.isZero())) {
            throw new IllegalArgumentException("a job's every must be longer than zero, not " + every);
        }
        if (days != null && !days.isBlank() && !"business".equals(days.trim())) {
            throw new IllegalArgumentException("a job's days is business or nothing, not '" + days + "'");
        }
        days = days == null || days.isBlank() ? null : days.trim();
    }

    /** A cron text in a zone. */
    public static JobSchedule cron(String text, ZoneId zone) {
        return new JobSchedule(text, zone, null, null, null);
    }

    /** A fixed period. */
    public static JobSchedule every(Duration period) {
        return new JobSchedule(null, null, period, null, null);
    }

    /** No clock: events and people only. */
    public static JobSchedule none() {
        return new JobSchedule(null, null, null, null, null);
    }

    /** Whether the clock starts this job at all. */
    public boolean timed() {
        return cron != null || every != null;
    }
}
