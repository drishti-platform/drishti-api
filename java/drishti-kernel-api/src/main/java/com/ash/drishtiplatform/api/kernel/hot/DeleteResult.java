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
package com.ash.drishtiplatform.api.kernel.hot;

import java.util.List;

/** PREVIEW. What an admin delete did: files removed now, entries marked (leased: removed when the last lease closes), refusals in words. */
public record DeleteResult(int deleted, int marked, long bytes, List<String> refused) {
    public DeleteResult {
        refused = List.copyOf(refused);
    }
}
