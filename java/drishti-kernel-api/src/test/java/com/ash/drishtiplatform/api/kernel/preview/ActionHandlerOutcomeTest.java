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

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** {@link ActionHandler.Outcome}: a value shown once is carried apart from the words and the output, and never printed. */
@Tag("kernel")
class ActionHandlerOutcomeTest {

    @Test
    void aValueShownOnceIsNeverPrinted() {
        ActionHandler.Outcome o = ActionHandler.Outcome.shownOnce("Made the token Risk notebook", "dtk_MARKER_SECRET");
        assertThat(o.done()).isTrue();
        assertThat(o.once()).isEqualTo("dtk_MARKER_SECRET");
        assertThat(o.words()).doesNotContain("MARKER");
        assertThat(o.output()).isEmpty();
        assertThat(o.toString()).doesNotContain("MARKER").contains("once=(hidden)");
    }

    @Test
    void everyOtherOutcomeShowsNothingOnce() {
        assertThat(ActionHandler.Outcome.done("ok").once()).isNull();
        assertThat(ActionHandler.Outcome.done("ok", Map.of("rows", 3)).once()).isNull();
        assertThat(ActionHandler.Outcome.refused(List.of(ActionHandler.Problem.of(null, "no"))).once()).isNull();
        assertThat(new ActionHandler.Outcome(true, List.of(), "w", Map.of()).toString()).doesNotContain("once");
    }
}
