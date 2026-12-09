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
 * Connection pooling for database connectors: the settings every connector shares ({@code com.ash.drishtiplatform.framework.common.pool.PoolSettings},
 * the site default {@code com.ash.drishtiplatform.framework.common.pool.SitePool}), a bounded pool that returns every borrow and reports leaks
 * ({@code com.ash.drishtiplatform.framework.common.pool.ResourcePool}), and the snapshot Admin shows ({@link com.ash.drishtiplatform.api.pool.PoolStats}).
 */
package com.ash.drishtiplatform.api.pool;
