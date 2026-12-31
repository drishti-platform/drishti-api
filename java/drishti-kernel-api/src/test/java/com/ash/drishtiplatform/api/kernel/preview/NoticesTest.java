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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ash.drishtiplatform.api.kernel.services.Kernel;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** {@link Notices}: a server that keeps no notices refuses every raise in words, with the code a module can act on. */
@Tag("kernel")
class NoticesTest {

    @Test
    void noneRefusesEveryRaise() {
        assertThatThrownBy(() -> Notices.NONE.raise("loads.failed", "alice", Map.of("load", "x")))
                .isInstanceOfSatisfying(Kernel.Refused.class, r -> {
                    assertThat(r.status()).isEqualTo(503);
                    assertThat(r.code()).isEqualTo("ACT-503");
                    assertThat(r.getMessage()).isEqualTo("this server keeps no notices");
                });
    }

    @Test
    void aModuleRaisesThroughItsOwnInstance() {
        Notices mine = (kind, to, fields) -> java.util.Optional.of(7L);
        assertThat(mine.raise("loads.failed", "alice", Map.of())).contains(7L);
    }
}
