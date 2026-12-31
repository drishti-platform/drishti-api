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

import java.util.Map;
import java.util.Objects;

/**
 * PREVIEW. How one run of a job ended, as one journal row says it.
 *
 * @param state {@code ok}, {@code skipped} (nothing to do, or overlap), {@code failed} or {@code refused} (not active, a full queue, a
 *     switch off: said in words, never an error)
 * @param words what happened, in plain words; never a row value, a secret or a stack trace
 * @param rows rows written or read, when the target counts them; 0 otherwise
 * @param facts small named facts for the journal (counts, dates, versions); never a row value, an input value or a secret
 */
public record JobResult(String state, String words, long rows, Map<String, Object> facts) {

    public static final String OK = "ok";
    public static final String SKIPPED = "skipped";
    public static final String FAILED = "failed";
    public static final String REFUSED = "refused";

    public JobResult {
        Objects.requireNonNull(state, "state");
        if (!(OK.equals(state) || SKIPPED.equals(state) || FAILED.equals(state) || REFUSED.equals(state))) {
            throw new IllegalArgumentException("a job result is ok, skipped, failed or refused, not '" + state + "'");
        }
        words = words == null ? "" : words;
        facts = facts == null ? Map.of() : Map.copyOf(facts);
    }

    public static JobResult ok(String words) {
        return new JobResult(OK, words, 0, Map.of());
    }

    public static JobResult ok(String words, long rows) {
        return new JobResult(OK, words, rows, Map.of());
    }

    public static JobResult skipped(String words) {
        return new JobResult(SKIPPED, words, 0, Map.of());
    }

    public static JobResult failed(String words) {
        return new JobResult(FAILED, words, 0, Map.of());
    }

    public static JobResult refused(String words) {
        return new JobResult(REFUSED, words, 0, Map.of());
    }
}
