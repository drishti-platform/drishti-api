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

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * One published read a module offers ({@code reads:} in its {@code module.yaml}): a table in the one table name space ({@code <module>.<name>})
 * whose rows come from a service ({@link ReadProvider}), answered as the person. A screen or a generated application reads only published reads
 * and lake tables; it names no URL. The JSON Schema of the key is {@code spec/module/reads.schema.json}. PREVIEW, as {@link ActionContract}.
 *
 * <pre>
 * reads:
 *   - name: users
 *     title: Users
 *     key: username
 *     requires: [admin]
 *     provider: identity.users
 *     search: [username, displayName, email]
 *     columns:
 *       username: {type: text}
 *       roles:    {type: list}
 *       self:     {type: boolean, words: "this row is the reader"}
 * </pre>
 *
 * @param name     the read's name within its module ({@code users}); published as {@code <module>.<name>}
 * @param title    what a person reads as the table's name
 * @param about    one sentence on what a row is (may be empty)
 * @param key      the column that names a row
 * @param columns  the columns, in order, by name
 * @param requires the roles of which a person must hold one (empty: every person the module is open to)
 * @param provider the {@link ReadProvider#id} that answers the rows
 * @param live     whether the rows follow changes (level 1.5 live tables); false: a snapshot per request
 * @param search   the columns a free-text search reads, server-side (empty: no search)
 */
public record ReadContract(String name, String title, String about, String key, Map<String, Column> columns, List<String> requires, String provider,
        boolean live, List<String> search) {

    /** The keys of one read. */
    public static final Set<String> KEYS = Set.of("name", "title", "about", "key", "columns", "requires", "provider", "live", "search");
    /** The column types. */
    public static final List<String> TYPES = List.of("text", "integer", "number", "boolean", "date", "timestamp", "list");
    /** The most columns of one read. */
    public static final int MAX_COLUMNS = 64;

    private static final Pattern NAME = Pattern.compile("^[a-z][a-z0-9_-]{0,63}$");
    private static final Pattern COLUMN = Pattern.compile("^[A-Za-z][A-Za-z0-9_]{0,63}$");
    private static final Pattern ID = Pattern.compile("^[a-z][a-z0-9-]{0,63}(\\.[a-z][a-z0-9-]{0,63}){1,3}$");
    private static final Pattern ROLE = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9_.:-]{0,63}$");

    /**
     * One column of a read.
     *
     * @param name  its name
     * @param type  one of {@link ReadContract#TYPES}
     * @param words what it holds, for a reader and a model (may be empty)
     * @param mask  the mask name the column carries (the site's masks decide who sees it), or null
     */
    public record Column(String name, String type, String words, String mask) {
        public Column {
            words = words == null ? "" : words;
        }
    }

    public ReadContract {
        about = about == null ? "" : about;
        columns = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(columns));
        requires = requires == null ? List.of() : List.copyOf(requires);
        search = search == null ? List.of() : List.copyOf(search);
    }

    /** The published table name: {@code <module>.<name>}. */
    public String table(String module) {
        return module + "." + name;
    }

    /**
     * The reads of a manifest's {@code reads:} value (null or absent: none). Refuses, with the words, an unknown key, a malformed name,
     * provider, column or role, a key or search column that is not a column, more than {@value #MAX_COLUMNS} columns and a repeated name.
     */
    public static List<ReadContract> listOf(Object raw, String where) {
        if (raw == null) {
            return List.of();
        }
        if (!(raw instanceof List<?> items)) {
            throw new IllegalArgumentException(where + ": `reads` is a list of reads ({name, title, key, columns, provider, ...})");
        }
        List<ReadContract> out = new ArrayList<>();
        Set<String> names = new HashSet<>();
        for (int i = 0; i < items.size(); i++) {
            ReadContract r = one(items.get(i), where + ": reads[" + i + "]");
            if (!names.add(r.name())) {
                throw new IllegalArgumentException(where + ": read '" + r.name() + "' is declared twice");
            }
            out.add(r);
        }
        return List.copyOf(out);
    }

    private static ReadContract one(Object raw, String where) {
        if (!(raw instanceof Map<?, ?> m)) {
            throw new IllegalArgumentException(where + ": a read is a mapping {name, title, key, columns, provider, ...}");
        }
        for (Object k : m.keySet()) {
            if (!KEYS.contains(String.valueOf(k))) {
                throw new IllegalArgumentException(where + ": unknown key '" + k + "' (a read has " + String.join(", ", KEYS.stream().sorted().toList()) + ")");
            }
        }
        String name = text(m, "name", where, NAME, "lower case, digits, _ and -");
        String at = where + " (" + name + ")";
        String title = text(m, "title", at, null, null);
        String provider = text(m, "provider", at, ID, "dotted lower-case words such as identity.users");
        if (!(m.get("columns") instanceof Map<?, ?> cols) || cols.isEmpty()) {
            throw new IllegalArgumentException(at + ": `columns` is a mapping name -> {type, words?, mask?} of at least one column");
        }
        if (cols.size() > MAX_COLUMNS) {
            throw new IllegalArgumentException(at + ": at most " + MAX_COLUMNS + " columns");
        }
        Map<String, Column> columns = new LinkedHashMap<>();
        for (Map.Entry<?, ?> e : cols.entrySet()) {
            String c = String.valueOf(e.getKey()).strip();
            if (!COLUMN.matcher(c).matches()) {
                throw new IllegalArgumentException(at + ": column name '" + c + "' is not a name");
            }
            if (!(e.getValue() instanceof Map<?, ?> cm)) {
                throw new IllegalArgumentException(at + ": column " + c + " is a mapping {type, words?, mask?}");
            }
            for (Object k : cm.keySet()) {
                if (!Set.of("type", "words", "mask").contains(String.valueOf(k))) {
                    throw new IllegalArgumentException(at + ": column " + c + " has an unknown key '" + k + "' (type, words, mask)");
                }
            }
            String type = cm.get("type") == null ? "" : String.valueOf(cm.get("type")).strip();
            if (!TYPES.contains(type)) {
                throw new IllegalArgumentException(at + ": column " + c + " `type` is one of " + String.join(", ", TYPES));
            }
            columns.put(c, new Column(c, type, cm.get("words") == null ? "" : String.valueOf(cm.get("words")).strip(),
                    cm.get("mask") == null ? null : String.valueOf(cm.get("mask")).strip()));
        }
        String key = text(m, "key", at, COLUMN, "a column name");
        if (!columns.containsKey(key)) {
            throw new IllegalArgumentException(at + ": `key` " + key + " is not one of its columns");
        }
        List<String> requires = names(m.get("requires"), at, "requires", ROLE);
        List<String> search = names(m.get("search"), at, "search", COLUMN);
        for (String s : search) {
            if (!columns.containsKey(s)) {
                throw new IllegalArgumentException(at + ": `search` column " + s + " is not one of its columns");
            }
        }
        Object live = m.get("live");
        Object about = m.get("about");
        return new ReadContract(name, title, about == null ? "" : String.valueOf(about).strip(), key, columns, requires, provider,
                Boolean.TRUE.equals(live) || "true".equals(String.valueOf(live)), search);
    }

    private static String text(Map<?, ?> m, String key, String where, Pattern p, String form) {
        Object v = m.get(key);
        String s = v == null ? "" : String.valueOf(v).strip();
        if (s.isEmpty() || v instanceof Map<?, ?> || v instanceof List<?>) {
            throw new IllegalArgumentException(where + ": `" + key + "` is required" + (form == null ? "" : " (" + form + ")"));
        }
        if (p != null && !p.matcher(s).matches()) {
            throw new IllegalArgumentException(where + ": `" + key + "` '" + s + "' is not " + form);
        }
        return s;
    }

    private static List<String> names(Object v, String where, String key, Pattern p) {
        if (v == null) {
            return List.of();
        }
        if (!(v instanceof List<?> l)) {
            throw new IllegalArgumentException(where + ": `" + key + "` is a list of names");
        }
        Set<String> out = new LinkedHashSet<>();
        for (Object o : l) {
            String s = o == null ? "" : String.valueOf(o).strip();
            if (!p.matcher(s).matches() || !out.add(s)) {
                throw new IllegalArgumentException(where + ": `" + key + "` entry '" + s + "' is not a name, or is repeated");
            }
        }
        return List.copyOf(out);
    }
}
