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
package com.ash.drishtiplatform.api.hot;

import java.io.Closeable;

/** PREVIEW. A reference-counted hold of one entry for one request: a leased file is never unmapped or deleted. Closed with the request. */
public interface HotLease extends Closeable {
    /** @return the truth about the leased entry (what it was built from) */
    HotStamp stamp();

    /** The tier that answered (for status and tests; a reader must not branch on it). */
    Tier tier();

    /** @return a view of the leased entry of the given type, valid while the lease is open */
    <V extends HotView> V view(Class<V> type);

    /** Ends the hold: the entry may be unmapped or deleted again once no lease holds it. */
    @Override
    void close();
}
