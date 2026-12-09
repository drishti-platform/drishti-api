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

import com.ash.drishtiplatform.api.engine.Visibility;

/**
 * What the host hands with a model query once it has compiled and secured it: the viewer's visibility (row rules, masks) and the actor, for the
 * audit line only. The engine never sees a person: it cannot vary an answer by {@code actor}.
 *
 * @param visibility what the query may be computed from (never null; use an empty visibility for none)
 * @param actor who asks, for the audit line only (null: no one, in tests)
 */
public record SecuredContext(Visibility visibility, String actor) {}
