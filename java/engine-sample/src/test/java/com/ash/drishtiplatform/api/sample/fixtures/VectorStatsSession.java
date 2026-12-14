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

import com.ash.drishtiplatform.api.engine.Answer;
import com.ash.drishtiplatform.api.engine.Answers;
import com.ash.drishtiplatform.api.engine.Descriptor;
import com.ash.drishtiplatform.api.engine.EngineContext;
import com.ash.drishtiplatform.api.engine.Tables;
import com.ash.drishtiplatform.api.engine.Control;
import com.ash.drishtiplatform.api.engine.DoubleVectors;
import com.ash.drishtiplatform.api.engine.EngineException;
import com.ash.drishtiplatform.api.engine.EngineFunction;
import com.ash.drishtiplatform.api.engine.Request;
import com.ash.drishtiplatform.api.engine.RowSet;
import com.ash.drishtiplatform.api.engine.Session;
import com.ash.drishtiplatform.api.engine.Snapshot;
import com.ash.drishtiplatform.api.engine.math.MathViews;
import com.ash.drishtiplatform.math.memory.SpanReduce;
import com.ash.drishtiplatform.math.stats.robust.Robust;
import java.util.List;

/** The fixture's session: it answers no output; its value is its two declared functions. */
public final class VectorStatsSession implements Session {
    private final EngineContext context;
    private final Descriptor descriptor;
    private final Snapshot snapshot;

    VectorStatsSession(EngineContext context, Descriptor descriptor, Snapshot snapshot) {
        this.context = context;
        this.descriptor = descriptor;
        this.snapshot = snapshot;
    }

    @Override
    public Snapshot snapshot() {
        return snapshot;
    }

    @Override
    public long memoryBytes() {
        return 0;
    }

    @Override
    public Answer ask(Request request, Control control) throws EngineException {
        // one fixed row, so the kit has a case that answers on which to run its function laws; the functions are the engine's work
        return Answers.complete(context, this, request, List.of(Tables.of(descriptor.schema("none")).row(1.0).build()));
    }

    @Override
    public void close() {
    }

    @EngineFunction(name = "row-mad", version = "1.0", description = "The median absolute deviation of one row's values (Drishti Math, Robust.mad)")
    public double rowMad(DoubleVectors rows, int row) throws EngineException {
        return Robust.mad(MathViews.row(rows, row), false);
    }

    @EngineFunction(name = "row-sum", version = "1.0", mergeable = true, description = "The sum of the given rows' values (Drishti Math, SpanReduce)")
    public double rowSum(DoubleVectors rows, RowSet set) throws EngineException {
        return SpanReduce.sum(MathViews.rows(rows, set));
    }

    @EngineFunction.Merge(name = "row-sum", version = "1.0")
    public double mergeRowSum(List<Double> partials) {
        double s = 0;
        for (double p : partials) {
            s += p;
        }
        return s;
    }
}
