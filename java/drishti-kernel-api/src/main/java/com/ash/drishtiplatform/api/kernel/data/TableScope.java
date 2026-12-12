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
package com.ash.drishtiplatform.api.kernel.data;

import java.util.Collection;
import java.util.Objects;

/**
 * The owner scope of a table: <b>shared</b> or <b>personal</b>.
 *
 * <ul>
 *   <li>A <b>shared</b> table has an ordinary name, {@code <domain>.<name>}. It is one table for everyone who may see it, and its row rules and
 *       masks decide what each viewer reads.</li>
 *   <li>A <b>personal</b> table has the id {@code personal:<name>} and belongs to one owner. The same id names a different table for each viewer,
 *       so the host resolves it per viewer. Only its owner sees it, through every way in: the catalogue, a query, a model query, the Offer,
 *       search and type-ahead.</li>
 * </ul>
 *
 * <p>Three rules follow, and they hold for every host.
 *
 * <ol>
 *   <li><b>Names.</b> A table id is an opaque string. The form {@code scheme:name} belongs to the host, and {@link #PERSONAL_PREFIX} is reserved:
 *       a shared definition never takes a personal id.</li>
 *   <li><b>Lookups are per viewer.</b> No lookup returns "the" catalogue or Offer without the viewer: each viewer's answer holds the shared tables
 *       they may see and their own personal tables.</li>
 *   <li><b>Cache keys carry the scope.</b> Every cache that holds table data or a catalogue answer puts {@link #key()} of the scope in its key, so a
 *       personal table, or a join of personal and shared data, never lands in an entry another viewer can read.</li>
 * </ol>
 *
 * <p>The scope is a final class with factories, not a record: a later kind of scope (a table shared with named users, a workspace, a tenant) can
 * be added without breaking a caller. Build one with {@link #SHARED} or {@link #personal(String)}; there is no public constructor.
 *
 * <p>The {@code owner} of a personal scope is the host's stable, opaque principal id. Today a host may use the user name; the design says user id.
 * A caller never parses it or builds one from display text: it passes on what the host's identity gave it.
 */
public final class TableScope {

    /** The reserved scheme of a personal table's id: {@code personal:<name>}. */
    public static final String PERSONAL_PREFIX = "personal:";

    /** The shared scope: the governed tables, one for everyone who may see them. */
    public static final TableScope SHARED = new TableScope(null);

    private final String owner;

    private TableScope(String owner) {
        this.owner = owner;
    }

    /** The host's stable, opaque principal id of the owner of a personal scope; null for the shared scope. */
    public String owner() {
        return owner;
    }

    /** The personal scope of {@code owner}. */
    public static TableScope personal(String owner) {
        if (owner == null || owner.isBlank()) {
            throw new IllegalArgumentException("a personal table belongs to a signed-in user: no owner given");
        }
        return new TableScope(owner);
    }

    /** True for the shared scope. */
    public boolean isShared() {
        return owner == null;
    }

    /** True for a personal scope. */
    public boolean isPersonal() {
        return owner != null;
    }

    /** True when {@code tableId} is a personal table's id: {@code personal:} followed by a name. */
    public static boolean isPersonal(String tableId) {
        return tableId != null && tableId.length() > PERSONAL_PREFIX.length() && tableId.startsWith(PERSONAL_PREFIX);
    }

    /** The personal id of {@code name}: {@code sales} gives {@code personal:sales}. */
    public static String personalId(String name) {
        Objects.requireNonNull(name, "name");
        return isPersonal(name) ? name : PERSONAL_PREFIX + name;
    }

    /** The name inside a personal id ({@code sales} of {@code personal:sales}); any other id unchanged. */
    public static String localName(String tableId) {
        return isPersonal(tableId) ? tableId.substring(PERSONAL_PREFIX.length()) : tableId;
    }

    /**
     * The scope a table id has for {@code viewer}: the viewer's personal scope for a personal id, else shared.
     *
     * @throws IllegalArgumentException for a personal id and no signed-in viewer (a personal table is read only by its owner)
     */
    public static TableScope of(String tableId, String viewer) {
        return isPersonal(tableId) ? personal(viewer) : SHARED;
    }

    /**
     * The scope of a request that reads {@code tableIds} for {@code viewer}: personal when any of them is personal, else shared. A request that
     * joins personal and shared tables is personal: its answer is the owner's alone.
     *
     * @throws IllegalArgumentException for a personal id and no signed-in viewer
     */
    public static TableScope of(Collection<String> tableIds, String viewer) {
        for (String id : tableIds) {
            if (isPersonal(id)) {
                return personal(viewer);
            }
        }
        return SHARED;
    }

    /**
     * The scope of something that reads tables of both scopes: shared and shared is shared; shared and personal is personal.
     *
     * @throws IllegalStateException for two different owners (no request reads two people's personal tables)
     */
    public TableScope and(TableScope other) {
        if (other == null || other.isShared()) {
            return this;
        }
        if (isShared() || owner.equals(other.owner)) {
            return other;
        }
        throw new IllegalStateException("one request reads one owner's personal tables, not two people's");
    }

    /** True when {@code viewer} may see a table of this scope by its scope alone: always for shared (its own rules still apply), the owner only for personal. */
    public boolean visibleTo(String viewer) {
        return isShared() || owner.equals(viewer);
    }

    /**
     * The scope's part of a cache key: {@code shared}, or {@code personal:<length>:<owner>}. The length makes the key unambiguous whatever the owner's
     * name holds, so no owner's key can be written as another's, or as a key of the shared scope.
     */
    public String key() {
        return isShared() ? "shared" : PERSONAL_PREFIX + owner.length() + ":" + owner;
    }

    @Override
    public boolean equals(Object o) {
        return o == this || (o instanceof TableScope t && Objects.equals(owner, t.owner));
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(owner);
    }

    @Override
    public String toString() {
        return key();
    }
}
