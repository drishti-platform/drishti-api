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
package com.ash.drishtiplatform.api.sample.fixtures;

import com.ash.drishtiplatform.api.engine.Control;
import com.ash.drishtiplatform.api.engine.Descriptors;
import com.ash.drishtiplatform.api.engine.EngineBase;
import com.ash.drishtiplatform.api.engine.Inputs;
import com.ash.drishtiplatform.api.engine.Snapshot;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/** A fixture of the kit's own tests: an engine with two declared functions that call Drishti Math through {@code MathViews}. */
public final class VectorStatsEngine extends EngineBase {

    public VectorStatsEngine() {
        super(Descriptors.parse(yaml()));
    }

    private static String yaml() {
        try (InputStream in = VectorStatsEngine.class.getResourceAsStream("/fixtures/vector-stats.engine.yaml")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public VectorStatsSession session(Snapshot snapshot, Inputs inputs, Control control) {
        return new VectorStatsSession(context(), descriptor(), snapshot);
    }
}
