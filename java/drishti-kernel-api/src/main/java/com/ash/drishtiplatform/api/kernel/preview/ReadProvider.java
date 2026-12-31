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
package com.ash.drishtiplatform.api.kernel.preview;

import com.ash.drishtiplatform.api.kernel.security.Principal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The rows of a published read ({@code reads:}, {@link ReadContract}) whose source is a service, not the lake. The server resolves the read as
 * offered to the person (module open, {@code requires}), checks the query against the declared columns (window, sort, filters, search) and then
 * asks the provider, which answers <b>as the person</b>: it may add per-caller columns (such as {@code self}) and must never hold one person's
 * answer for another. A provider is a bean of a capability or a Java module, offered only while a manifest declares a read naming it.
 * PREVIEW, as {@link ActionContract}.
 */
public interface ReadProvider {

    /** The provider's id, as a read's {@code provider:} names it ({@code identity.users}). */
    String id();

    /**
     * One window of rows, as the person.
     *
     * @param who  the person
     * @param read the declaration (its columns are the only ones the rows carry)
     * @param q    the query, already checked against the declaration
     */
    Page rows(Principal who, ReadContract read, Query q);

    /**
     * A query of a read.
     *
     * @param start   the first row of the window (0-based)
     * @param size    the most rows of the window (1 to {@value #MAX_WINDOW})
     * @param sort    the order, first key first (declared columns only)
     * @param filters equality filters by column: a text, a number, a boolean, or a list meaning "any of" (declared columns only)
     * @param search  free text matched against the read's {@code search:} columns (empty: none)
     */
    record Query(int start, int size, List<Sort> sort, Map<String, Object> filters, String search) {
        public Query {
            sort = sort == null ? List.of() : List.copyOf(sort);
            filters = filters == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(filters));
            search = search == null ? "" : search;
        }
    }

    /** The most rows of one window. */
    int MAX_WINDOW = 500;

    /** One sort key. */
    record Sort(String column, boolean descending) {}

    /**
     * One window of rows: each row by column name (declared columns only), the total that matches the query, and a version stamp that changes
     * whenever the answer would.
     */
    record Page(List<Map<String, Object>> rows, long total, String version) {
        public Page {
            rows = rows == null ? List.of() : List.copyOf(rows);
            version = version == null ? "" : version;
        }
    }
}
