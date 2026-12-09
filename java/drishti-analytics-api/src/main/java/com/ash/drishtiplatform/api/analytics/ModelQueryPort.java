/*
 * Project Drishti · Any data. Any domain. One grammar.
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
package com.ash.drishtiplatform.api.analytics;

import com.ash.drishtiplatform.api.engine.Answer;

/**
 * The model-query port: a host asks Analytics for the answer to a {@link ModelQuery}. The host's model layer parses, checks, compiles and secures the
 * query (row rules, masks, entitlements, layers, dates); the engine computes. The answer is the engine API's {@link Answer}: tables {@code cells},
 * {@code members}, {@code changes} and, for a detail query, {@code rows}, each marked {@code exact}, {@code approximate}, {@code partial} or
 * {@code thinned}.
 */
public interface ModelQueryPort {

    /** The answer to {@code query}, computed from what {@code context} lets the viewer see. */
    Answer query(ModelQuery query, SecuredContext context);
}
