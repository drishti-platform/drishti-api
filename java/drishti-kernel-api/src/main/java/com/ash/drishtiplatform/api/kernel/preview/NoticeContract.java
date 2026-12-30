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
 * One notice kind a module may raise ({@code notices:} in its {@code module.yaml}; KV-D1 D1-12, amended by KG-2 fixes 13 and 14). The inbox is
 * the one store: a raised notice is one inbox row of the person it is for, read as the live table {@code kernel.notices} and marked read through
 * {@code kernel.notices.mark-read}. A module raises only its own kinds; the person must hold one of {@link #requires} when it is raised and
 * again when it is read. Fields hold keys and small facts of the declared types, never a row value or a masked column. PREVIEW.
 *
 * <pre>
 * notices:
 *   - { id: loads.failed, title: A load failed, fields: { load: text, reason: text }, requires: [data-admin] }
 * </pre>
 *
 * @param id       the kind: dotted lower-case words, unique on the server ({@code loads.failed})
 * @param title    what a person reads as the notice's head
 * @param fields   the facts it carries, {@code name: type} ({@link #FIELD_TYPES}), at most {@value #MAX_FIELDS}
 * @param requires roles of which the person must hold one (empty: anyone the module is open to)
 */
public record NoticeContract(String id, String title, Map<String, String> fields, List<String> requires) {

    /** The keys of one notice kind. */
    public static final Set<String> KEYS = Set.of("id", "title", "fields", "requires");
    /** The types a notice field may have. */
    public static final List<String> FIELD_TYPES = List.of("text", "integer", "number", "boolean", "date", "timestamp");
    /** The most fields of one kind. */
    public static final int MAX_FIELDS = 20;
    /** The most bytes of one notice's fields as JSON (the inbox column holds this much). */
    public static final int MAX_FIELD_BYTES = 4096;

    private static final Pattern ID = Pattern.compile("^[a-z][a-z0-9-]{0,63}(\\.[a-z][a-z0-9-]{0,63}){1,3}$");
    private static final Pattern FIELD = Pattern.compile("^[a-z][a-zA-Z0-9_]{0,63}$");
    private static final Pattern ROLE = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9_.:-]{0,63}$");

    public NoticeContract {
        fields = fields == null ? Map.of() : java.util.Collections.unmodifiableMap(new LinkedHashMap<>(fields));
        requires = requires == null ? List.of() : List.copyOf(requires);
    }

    /**
     * The fields of one raise checked against the kind: only declared names, each of its type, the whole at most {@value #MAX_FIELD_BYTES}
     * bytes as JSON. Answers the problem in words (never repeating a value), or null.
     */
    public String problem(Map<String, ?> given) {
        if (given == null) {
            return null;
        }
        for (Map.Entry<String, ?> e : given.entrySet()) {
            String type = fields.get(e.getKey());
            if (type == null) {
                return "the notice " + id + " has no field " + e.getKey() + " (it has " + String.join(", ", fields.keySet()) + ")";
            }
            Object v = e.getValue();
            if (v == null) {
                continue;
            }
            boolean ok = switch (type) {
                case "text", "date", "timestamp" -> v instanceof String s && s.length() <= 500;
                case "integer" -> v instanceof Integer || v instanceof Long || (v instanceof Number n && n.doubleValue() == Math.rint(n.doubleValue()));
                case "number" -> v instanceof Number;
                case "boolean" -> v instanceof Boolean;
                default -> false;
            };
            if (!ok) {
                return "the field " + e.getKey() + " of the notice " + id + " is " + type + (type.equals("text") ? " of at most 500 characters" : "");
            }
        }
        return null;
    }

    /**
     * The notice kinds of a manifest's {@code notices:} value (null or absent: none). Refuses, with the words, an unknown key, a malformed id,
     * title, field or role, a type outside {@link #FIELD_TYPES} and a repeated id.
     */
    public static List<NoticeContract> listOf(Object raw, String where) {
        if (raw == null) {
            return List.of();
        }
        if (!(raw instanceof List<?> items)) {
            throw new IllegalArgumentException(where + ": `notices` is a list of notice kinds ({id, title, fields, requires})");
        }
        List<NoticeContract> out = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < items.size(); i++) {
            NoticeContract n = one(items.get(i), where + ": notices[" + i + "]");
            if (!ids.add(n.id())) {
                throw new IllegalArgumentException(where + ": notice '" + n.id() + "' is declared twice");
            }
            out.add(n);
        }
        return List.copyOf(out);
    }

    private static NoticeContract one(Object raw, String where) {
        if (!(raw instanceof Map<?, ?> m)) {
            throw new IllegalArgumentException(where + ": a notice kind is a mapping {id, title, fields, requires}");
        }
        for (Object k : m.keySet()) {
            if (!KEYS.contains(String.valueOf(k))) {
                throw new IllegalArgumentException(where + ": unknown key '" + k + "' (a notice kind has fields, id, requires, title)");
            }
        }
        String id = m.get("id") == null ? "" : String.valueOf(m.get("id")).strip();
        if (!ID.matcher(id).matches()) {
            throw new IllegalArgumentException(where + ": `id` '" + id + "' is not dotted lower-case words such as loads.failed");
        }
        String at = where + " (" + id + ")";
        String title = m.get("title") == null ? "" : String.valueOf(m.get("title")).strip();
        if (title.isEmpty() || title.length() > 200) {
            throw new IllegalArgumentException(at + ": `title` is required (at most 200 characters)");
        }
        Map<String, String> fields = new LinkedHashMap<>();
        if (m.get("fields") != null) {
            if (!(m.get("fields") instanceof Map<?, ?> f) || f.size() > MAX_FIELDS) {
                throw new IllegalArgumentException(at + ": `fields` is a mapping name -> type of at most " + MAX_FIELDS + " fields");
            }
            for (Map.Entry<?, ?> e : f.entrySet()) {
                String name = String.valueOf(e.getKey()).strip();
                String type = String.valueOf(e.getValue()).strip();
                if (!FIELD.matcher(name).matches()) {
                    throw new IllegalArgumentException(at + ": field name '" + name + "' is not a name (a letter, then letters, digits and _)");
                }
                if (!FIELD_TYPES.contains(type)) {
                    throw new IllegalArgumentException(at + ": field " + name + " has the type " + type + " (one of " + String.join(", ", FIELD_TYPES) + ")");
                }
                fields.put(name, type);
            }
        }
        List<String> requires = new ArrayList<>();
        if (m.get("requires") != null) {
            if (!(m.get("requires") instanceof List<?> l)) {
                throw new IllegalArgumentException(at + ": `requires` is a list of roles");
            }
            Set<String> seen = new LinkedHashSet<>();
            for (Object o : l) {
                String r = o == null ? "" : String.valueOf(o).strip();
                if (!ROLE.matcher(r).matches() || !seen.add(r)) {
                    throw new IllegalArgumentException(at + ": `requires` entry '" + r + "' is not a role, or is named twice");
                }
            }
            requires.addAll(seen);
        }
        return new NoticeContract(id, title, fields, requires);
    }
}
