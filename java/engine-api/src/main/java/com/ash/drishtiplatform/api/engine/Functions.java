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
import java.util.List;

/**
 * The host's function catalogue (specification 19.8, engine API 0.1.6; mapped inputs 0.1.7): the one service through which an engine, a pack or a person
 * calls a named function, whatever language the function is written in. A caller cannot tell the language. The host owns who may call
 * what (roles, licence) and writes one audit line per call; the engine only names the person it acts for ({@link Call#forRequest}).
 * A host without a catalogue answers {@link #NONE}.
 */
public interface Functions {

    /** Every function in every state, sorted by reference. */
    List<FunctionInfo> list();

    /** A call of {@code ref} ({@code owner/name@version}); an unknown reference is {@code ENG-3006} REFUSED. */
    Call function(String ref) throws EngineException;

    /** One call being built; use it once. */
    interface Call {

        /** Names an input table. */
        Call input(String name, Table table);

        /**
         * API 0.1.7: names an input the host reads in place from a file it owns ({@link MappedInput}), without a copy. The default refuses
         * ({@code ENG-3007}): only a host that takes mapped inputs overrides it, and then only for functions that declare the input {@code mapped}.
         */
        default Call mapped(String name, MappedInput input) throws EngineException {
            throw new EngineException("ENG-3007", EngineException.Kind.REFUSED, "this host takes no mapped inputs");
        }

        /** A parameter; JSON values only (text, numbers, flags). */
        Call param(String name, Object value);

        /** The latest instant the call may end. */
        Call deadline(Instant at);

        /** The person the engine acts for: the host resolves them from the request in flight ({@code ENG-3008} when it is not). */
        Call forRequest(Request request);

        /** Runs the call; the result is closed by the caller. */
        FunctionResult call() throws EngineException;
    }

    /** No catalogue: {@link #list()} is empty and {@link #function} is {@code ENG-7011}. */
    Functions NONE = new Functions() {
        @Override
        public List<FunctionInfo> list() {
            return List.of();
        }

        @Override
        public Call function(String ref) throws EngineException {
            throw new EngineException("ENG-7011", EngineException.Kind.UNAVAILABLE,
                    "this host has no function catalogue: an engine that needs it is off on this host");
        }
    };
}
