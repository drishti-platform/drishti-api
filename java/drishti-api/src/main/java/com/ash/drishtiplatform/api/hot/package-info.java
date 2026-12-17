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
/**
 * PREVIEW. The hot-memory types a plugin or a module uses: what it builds ({@link com.ash.drishtiplatform.api.hot.HotBuilder}), what it leases
 * ({@link com.ash.drishtiplatform.api.hot.HotLease}) and the one door ({@link com.ash.drishtiplatform.api.hot.HotAccess}). The admin side
 * (status, pin, schedule, delete, health) is {@code api.kernel.hot.HotMemory}, which a plugin never sees.
 */
package com.ash.drishtiplatform.api.hot;
