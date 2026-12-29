/*
 * Drishti Engine · engines by contract, proven with a JDK only.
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
package com.ash.drishtiplatform.api.engine.tck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ash.drishtiplatform.api.engine.Answer;
import com.ash.drishtiplatform.api.engine.Answers;
import com.ash.drishtiplatform.api.engine.Finding;
import com.ash.drishtiplatform.api.engine.Status;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The findings of an answer (engine API 0.1.12, specification 19.10): optional, kept by every copy of the answer, and well formed. */
class FindingsLawTest {

    private static Finding f(String rule, String date, long checked, long failing, String words) {
        return new Finding("pnl-vector", date, rule, "warn", checked, failing, words, List.of());
    }

    @Test
    void anAnswerWithoutFindingsIsAsBefore() {
        Answer a = new Answer(Status.COMPLETE, List.of(), List.of(), null, List.of("n"));
        assertThat(a.findings()).isEmpty();
        Answer b = Answers.withFindings(a, List.of(f("vector-length", "2026-12-24", 10, 2, "2 vectors are short")));
        assertThat(b.findings()).hasSize(1);
        assertThat(Answers.withNotes(b, List.of("more")).findings()).as("notes keep the findings").hasSize(1);
        assertThat(b.notes()).containsExactly("n");
    }

    @Test
    void aFindingIsCutAndDefaulted() {
        Finding x = new Finding("k", null, "r", null, -1, -2, null, Collections.nCopies(30, "K"));
        assertThat(x.onFail()).isEqualTo("warn");
        assertThat(x.sampleKeys()).hasSize(Finding.MAX_KEYS);
        assertThat(x.checked()).isZero();
        assertThat(new Finding("k", null, "r", "hold", 0, 0, "w", null).onFail()).isEqualTo("hold");
        assertThatThrownBy(() -> new Finding("", null, "r", null, 0, 0, "", null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theLawSaysWhatIsWrong() {
        assertThat(Laws.findingProblem(f("vector-length", "2026-12-24", 10, 2, "2 vectors are short"))).isNull();
        assertThat(Laws.findingProblem(f("Vector Length", null, 10, 2, "w"))).contains("not a stable name");
        assertThat(Laws.findingProblem(f("r", "24/12/2026", 10, 2, "w"))).contains("not an ISO date");
        assertThat(Laws.findingProblem(f("r", null, 2, 10, "w"))).contains("10 rows fail of 2 checked");
        assertThat(Laws.findingProblem(f("r", null, 2, 1, " "))).contains("has no words");
        assertThat(Laws.ALL).contains("findings");
    }
}
