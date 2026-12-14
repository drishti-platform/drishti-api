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
package com.ash.drishtiplatform.api.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import org.junit.jupiter.api.Test;

/** The function catalogue's API types (engine API 0.1.6, specification 19.8). */
class FunctionsApiTest {

    @Test
    void noCatalogueIsEng7011InWordsAndListsNothing() {
        assertThat(Functions.NONE.list()).isEmpty();
        assertThatThrownBy(() -> Functions.NONE.function("a/b@1")).isInstanceOfSatisfying(EngineException.class, e -> {
            assertThat(e.code()).isEqualTo("ENG-7011");
            assertThat(e.kind()).isEqualTo(EngineException.Kind.UNAVAILABLE);
            assertThat(e.getMessage()).isEqualTo("this host has no function catalogue: an engine that needs it is off on this host");
        });
    }

    @Test
    void aContextWithoutOneAnswersNone() {
        assertThat(Functions.NONE).isNotNull();
    }

    @Test
    void aReferenceThatBreaksTheFormatIsRefusedByName() {
        for (String bad : new String[] {"nope", "a@1", "A/b@1", "a/b", "a/b@x", "a/b@1.", "/b@1", "a//b@1"}) {
            assertThatThrownBy(() -> new FunctionInfo(bad, "a", "t", "d", null, null, null, "table", false, false, null, null))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining(bad);
        }
        for (String good : new String[] {"compute-demo/path-sum@1", "vector-stats/row-mad@1.0", "p/a/b@2"}) {
            FunctionInfo f = new FunctionInfo(good, "o", "t", "d", null, null, null, "table", false, true, null, null);
            assertThat(f.state()).isEqualTo(FunctionInfo.State.AVAILABLE);
            assertThat(f.inputs()).isEmpty();
        }
    }

    @Test
    void aResultHoldsExactlyOneOfTablesOrAValue() {
        assertThatThrownBy(() -> FunctionResult.ofTables(Map.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> FunctionResult.ofValue(null)).isInstanceOf(IllegalArgumentException.class);
        FunctionResult v = FunctionResult.ofValue(2.5);
        assertThat(v.value()).isEqualTo(2.5);
        assertThat(v.tables()).isEmpty();
        v.close();
    }
}
