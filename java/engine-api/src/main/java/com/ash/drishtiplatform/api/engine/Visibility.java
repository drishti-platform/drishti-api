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

import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * What a request may be computed from. {@code signature}: equal for two visibilities exactly when they are the same rule (an engine keys
 * any per-viewer cache by it; a host puts the grants into it). {@code rows}: input name to filter, for every input that declares scope
 * columns. {@code masked}: columns of outputs the host will mask (an engine MAY skip computing them). {@code grants} (engine API 0.1.12,
 * specification 8.6 rule 8): the caller's node grants, built by the host from the caller's roles when the engine's file names where grants
 * live ({@code access.grants}); null when the host declares none. An engine that reads grants refuses a request whose grants are null
 * ({@code ENG-4001}): nothing is implied.
 */
public record Visibility(String signature, Map<String, Filter> rows, Set<String> masked, Grants grants) {

    public Visibility {
        rows = Map.copyOf(rows == null ? Map.of() : rows);
        masked = Set.copyOf(masked == null ? Set.of() : masked);
    }

    /** A visibility without grants (the engine's file names none). */
    public Visibility(String signature, Map<String, Filter> rows, Set<String> masked) {
        this(signature, rows, masked, null);
    }

    /**
     * The caller's node grants. {@code all}: every node at every level (an unlimited caller, the system, or security off); then
     * {@code levels} is empty. Otherwise {@code levels} maps a node id to the widest level the caller holds on it, one of
     * {@link #LEVELS}; an empty map sees nothing. A node's grant covers the rows of its members.
     */
    public record Grants(boolean all, SortedMap<String, String> levels) {

        /** The levels, narrowest first: {@code aggregate} shows the node's figures, {@code positions} also its single positions and trades. */
        public static final java.util.List<String> LEVELS = java.util.List.of("aggregate", "positions");

        /** Every node at every level. */
        public static final Grants ALL = new Grants(true, null);

        /** No node: the caller sees nothing. */
        public static final Grants NONE = new Grants(false, null);

        public Grants {
            SortedMap<String, String> copy = new TreeMap<>(levels == null ? Map.of() : levels);
            if (all && !copy.isEmpty()) {
                throw new IllegalArgumentException("grants: all carries no node levels");
            }
            for (Map.Entry<String, String> e : copy.entrySet()) {
                if (e.getKey() == null || e.getKey().isBlank() || !LEVELS.contains(e.getValue())) {
                    throw new IllegalArgumentException("grants: node '" + e.getKey() + "' has level '" + e.getValue() + "'; a level is aggregate or positions");
                }
            }
            levels = java.util.Collections.unmodifiableSortedMap(copy);
        }

        /** The grants' part of a visibility signature: {@code all}, or the sorted {@code node=level} pairs. */
        public String signature() {
            if (all) {
                return "all";
            }
            StringBuilder b = new StringBuilder("nodes[");
            levels.forEach((k, v) -> b.append(k).append('=').append(v).append(';'));
            return b.append(']').toString();
        }
    }
}
