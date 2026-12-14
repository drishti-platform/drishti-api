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
package com.ash.drishtiplatform.api.engine.math;

import com.ash.drishtiplatform.api.engine.Columns;
import com.ash.drishtiplatform.api.engine.DoubleVectors;
import com.ash.drishtiplatform.api.engine.EngineException;
import com.ash.drishtiplatform.api.engine.RowSet;
import com.ash.drishtiplatform.math.core.Vec;
import com.ash.drishtiplatform.math.memory.Lease;
import com.ash.drishtiplatform.math.memory.Span;
import java.util.ArrayList;
import java.util.List;

/**
 * The engine kit's adapter to Drishti Math (engine API 0.1.5, specification 18.x): host vectors and columns as Drishti Math views, without a copy.
 * Every view is a window on the host's memory and stays valid while the engine lease is open; after it closed, a {@link Span} made by
 * {@link #rows} refuses in Drishti Math's words and a new view refuses with {@code ENG-5024}. Drishti Math is float64: {@code FloatVectors} are not
 * adapted (a function on float rows adds them into double storage in the host's order). No state.
 */
public final class MathViews {
    private MathViews() {
    }

    /** The engine lease as a Drishti Math lease: open while the engine lease is open (polled at every access). */
    public static Lease lease(com.ash.drishtiplatform.api.engine.Lease lease) {
        return Lease.watching("engine data of version " + lease.version(), lease::open);
    }

    /** Row {@code i} of {@code v} as a vector of {@code width()} values (a short row reads zeros past its length). {@code ENG-5024} when the lease closed. */
    public static Vec row(DoubleVectors v, int i) throws EngineException {
        v.lease().check();
        return Vec.of(v.row(i));
    }

    /** The rows of {@code rows} in ascending order as one span, one chunk per row, following the engine lease. {@code ENG-5024} when it closed. */
    public static Span rows(DoubleVectors v, RowSet rows) throws EngineException {
        v.lease().check();
        List<Vec> chunks = new ArrayList<>(rows.size());
        for (int r : rows.toArray()) {
            chunks.add(Vec.of(v.row(r)));
        }
        return Span.of(lease(v.lease()), chunks.toArray(new Vec[0]));
    }

    /** The numeric column {@code column} as a vector (a null reads NaN, as {@link Columns#numbers} says). {@code ENG-5024} when the lease closed. */
    public static Vec numbers(Columns c, String column) throws EngineException {
        c.lease().check();
        return Vec.of(c.numbers(column));
    }
}
