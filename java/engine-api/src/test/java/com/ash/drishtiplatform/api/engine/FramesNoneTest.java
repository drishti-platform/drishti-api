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

import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The frames API types (engine API 0.1.11, specification 19.9): a host without frames is ENG-7012 in words. */
class FramesNoneTest {

    private static final String WORDS = "this host runs no frames: an engine that needs them is off on this host";

    @Test
    void aContextWithoutFramesAnswersNone() {
        EngineContext c = (EngineContext) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {EngineContext.class},
                (p, m, a) -> {
                    if (m.isDefault()) {
                        return java.lang.invoke.MethodHandles.privateLookupIn(EngineContext.class, java.lang.invoke.MethodHandles.lookup())
                                .unreflectSpecial(m, EngineContext.class).bindTo(p).invokeWithArguments(a == null ? new Object[0] : a);
                    }
                    return null;
                });
        assertThat(c.frames()).isSameAs(Frames.NONE);
    }

    @Test
    void everyCallIsEng7012InWords() {
        assertThatThrownBy(() -> Frames.NONE.plan("{}")).isInstanceOfSatisfying(EngineException.class, e -> {
            assertThat(e.code()).isEqualTo("ENG-7012");
            assertThat(e.kind()).isEqualTo(EngineException.Kind.UNAVAILABLE);
            assertThat(e.getMessage()).isEqualTo(WORDS);
        });
    }

    @Test
    void closingAResultTwiceIsSafe() {
        int[] closed = {0};
        FrameResult r = new FrameResult() {
            private boolean done;

            @Override
            public Table table() {
                return null;
            }

            @Override
            public Optional<MappedInput> mapped() {
                return Optional.empty();
            }

            @Override
            public String engine() {
                return "java";
            }

            @Override
            public void close() {
                if (!done) {
                    done = true;
                    closed[0]++;
                }
            }
        };
        r.close();
        r.close();
        assertThat(closed[0]).isEqualTo(1);
        assertThat(r.engine()).isEqualTo("java");
    }
}
