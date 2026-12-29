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

/** The version of the engine API this artifact is: what a descriptor's {@code api} names when an engine is compiled against it. */
public final class EngineApi {

    /**
     * The artefact's version without {@code -SNAPSHOT}: the engine API version is the version of this artefact (read from
     * {@code META-INF/drishti-engine/engine-api.properties}, filled at build time). {@code major.minor}, or {@code major.minor.patch} below
     * 1.0, where the minor counts as the major and the patch as the minor (section 17.5). 0.1.12 adds {@link Visibility#grants()} (the caller's node grants, built by the host) and {@link InputTable#mapped} (an input as a host file read in place), {@link Finding} and {@link Answer#findings()} (what an engine's intake found wrong, for the server's data quality). 0.1.11 adds {@link Frames} ({@link EngineContext#frames()}) and {@link FrameResult}. 0.1.10 adds {@link Scratch} ({@link ImageWriter#scratch}: host-owned scratch rows for an image build). 0.1.7 adds {@link MappedInput} (a host-owned file read in place) and {@link Columns#listValues}. 0.1.6 adds {@link Functions} (the host's function catalogue), {@link FunctionInfo} and {@link FunctionResult}. 0.1.5 adds {@code MathViews} (module engine-math, the adapter to Drishti Math). 0.1.4 adds the descriptor key {@code platform.math} (Drishti Math, the host's fourth family library). 0.1.3 adds {@link TableFiles} ({@link EngineContext#tableFiles()}) and {@link Worker.Progress}. 0.1.2 adds {@link Table#columns()}, {@link Table#inPlace()} and {@link Columns#list} (answer tables a host reads in place). 0.1.1 adds {@code EngineBase}, {@code Health}'s
     * roll-up, {@link Columns}, {@code length} and the views of {@link VectorViews}, the worker seam ({@link EngineContext#workers()},
     * {@link Workers}, {@link Worker}, {@link WorkerSpec}) and {@link Session#trim} to 0.1; the kit proves from
     * {@code META-INF/drishti-engine/api-since.txt} that a descriptor's {@code api} is not lower than what its classes use. 0.2 removes
     * {@link Batch} and {@link VectorSink}.
     */
    public static final String VERSION = read();

    /** The descriptor format this API reads ({@code engine: 1}). */
    public static final int FORMAT = 1;

    private EngineApi() {
    }

    private static String read() {
        try (java.io.InputStream in = EngineApi.class.getResourceAsStream("/META-INF/drishti-engine/engine-api.properties")) {
            java.util.Properties p = new java.util.Properties();
            p.load(in);
            return p.getProperty("version").trim().split("-", 2)[0];
        } catch (java.io.IOException | RuntimeException e) {
            throw new IllegalStateException("the engine API version is not in the engine-api artefact: " + e, e);
        }
    }
}
