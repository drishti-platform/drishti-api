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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MappedInputSeveralTest {

    @Test
    void oneFailingReleaseLeaksNoneOfTheRest() {
        List<String> released = new ArrayList<>();
        List<MappedInput> files = new ArrayList<>();
        for (String name : List.of("a", "b", "c")) {
            files.add(MappedInput.held(Path.of("/hot/" + name).toAbsolutePath(), Map.of(), () -> {
                released.add(name);
                if (!name.equals("c")) {
                    throw new IllegalStateException(name);
                }
            }));
        }
        MappedInput all = MappedInput.several(files);
        assertEquals("a", assertThrows(IllegalStateException.class, all::close).getMessage());
        assertEquals(List.of("a", "b", "c"), released);
    }
}
