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

import java.time.Instant;

/**
 * The host's frames (specification 19.9, engine API 0.1.11): how an engine runs a frame plan (Drishti Math's plan format v1, by reference)
 * over tables and files and reads the answer in place, without linking a frame, Arrow or Polars class. Arrow only: no frame type crosses
 * this API. The plan goes in as plan JSON text, data goes in as a {@link Table} or a {@link MappedInput}, the answer comes out as a
 * {@link FrameResult}. The host chooses the engine ({@code compute.frames.engine}), owns who may read what, and writes one audit line per
 * run (the person, the sources by name, the rows out, the engine, the milliseconds; never a value). A host without frames answers
 * {@link #NONE}.
 */
public interface Frames {

    /**
     * Starts a run of {@code planJson}. The host reads the plan now: bad JSON, an unknown operation or a missing attribute is {@code ENG-3009}
     * REFUSED in the frame contract's words.
     */
    Run plan(String planJson) throws EngineException;

    /** One run being built; use it once. */
    interface Run {

        /** Names the source {@code name} of the plan, as a table (columns of float64, int64, bool or utf8; any other column is {@code ENG-3009}). */
        Run source(String name, Table table) throws EngineException;

        /** Names the source {@code name} as a host file read in place: {@link MappedInput.Kind#ARROW_FILE} only (a matrix is {@code ENG-3009}). */
        Run source(String name, MappedInput input) throws EngineException;

        /** The latest instant the run may end. */
        Run deadline(Instant at);

        /** The person the engine acts for: the host resolves them from the request in flight ({@code ENG-3008} when it is not). */
        Run forRequest(Request request);

        /**
         * Runs the plan. A source the plan names but the run does not give, a type error and a schema error are {@code ENG-3009}, reported before any
         * data moves; a failure while the plan runs is {@code ENG-5xxx} as the host maps it. The result is closed by the caller.
         */
        FrameResult run() throws EngineException;
    }

    /** No frames: every call is {@code ENG-7012} UNAVAILABLE in words. */
    Frames NONE = new Frames() {
        @Override
        public Run plan(String planJson) throws EngineException {
            throw new EngineException("ENG-7012", EngineException.Kind.UNAVAILABLE,
                    "this host runs no frames: an engine that needs them is off on this host");
        }
    };
}
