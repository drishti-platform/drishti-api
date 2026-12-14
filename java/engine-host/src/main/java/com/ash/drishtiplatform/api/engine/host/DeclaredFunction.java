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
package com.ash.drishtiplatform.api.engine.host;

/**
 * A function an engine declares with {@code @EngineFunction} (specification 19.7), as the host lists it. {@code AVAILABLE}: bound to its method and
 * checked; {@code OFF}: it cannot be called, and {@code reason} says why in words ({@code ENG-1019}). Whether the host's administrator enabled it is
 * the host's own state, not here.
 */
public record DeclaredFunction(String engine, String name, String version, String description, boolean mergeable, String className, String method,
        String descriptor, State state, String reason) {

    /** Whether the function can be called. */
    public enum State { AVAILABLE, OFF }
}
