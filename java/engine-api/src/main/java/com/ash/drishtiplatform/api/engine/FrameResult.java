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

import java.util.Optional;

/**
 * What a frame run answered (specification 19.9, engine API 0.1.11). Close it when done: the host holds the result file until then.
 */
public interface FrameResult extends AutoCloseable {

    /** The answer; {@link Table#columns()} reads it in place, as a mapped answer of a pack function is read. */
    Table table();

    /** Present when the answer is a host file, so an engine hands it on to {@link Functions.Call#mapped} or {@link Frames.Run#source} without a copy. */
    Optional<MappedInput> mapped();

    /** The engine that ran the plan: {@code java} or {@code polars}. */
    String engine();

    /** Releases the result file's folder; safe to call twice. */
    @Override
    void close();
}
