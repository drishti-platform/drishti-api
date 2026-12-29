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
package com.ash.drishtiplatform.api.kernel.quality;

import com.ash.drishtiplatform.api.kernel.services.Kernel;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Locale;

/**
 * The server's data quality, as a module uses it (kernel API 1.2; {@code Kernel.quality()}). A server without data quality answers
 * {@link #NONE}: every state is {@link State#NOT_CHECKED}, findings are dropped, nothing is refused.
 */
public interface Quality {

    /** The state of a kind on a business date: the worst of its latest run, or held. */
    enum State {
        /** Every rule passed. */
        PASSED,
        /** A warn rule failed. */
        WARNED,
        /** A hold rule failed and the hold was released. */
        FAILED,
        /** A data hold is in place: official results and scheduled sends of the date wait. */
        HELD,
        /** A run is queued or running. */
        CHECKING,
        /** No run yet. */
        NOT_CHECKED;

        /** The word the API and the marks use ({@code not-checked}). */
        public String word() {
            return name().toLowerCase(Locale.ROOT).replace('_', '-');
        }
    }

    /** The state of {@code kind} on {@code date}. */
    State state(String kind, LocalDate date);

    /** Records what a module's intake found (a result of source {@code engine}); a finding with {@code onFail} hold places a data hold. */
    void report(Finding finding);

    /**
     * Refuses publishing an official result of {@code date} whose input kinds include one that is held or still being checked: a
     * {@link Kernel.Refused} with status 409 and code {@code DRS-4091} that names the hold and who can release it. Returns quietly otherwise.
     */
    void requirePublishable(Collection<String> inputKinds, LocalDate date);

    /** No data quality on this server. */
    Quality NONE = new Quality() {
        @Override
        public State state(String kind, LocalDate date) {
            return State.NOT_CHECKED;
        }

        @Override
        public void report(Finding finding) {
            // nothing to record on a server without data quality
        }

        @Override
        public void requirePublishable(Collection<String> inputKinds, LocalDate date) {
            // nothing is held on a server without data quality
        }
    };
}
