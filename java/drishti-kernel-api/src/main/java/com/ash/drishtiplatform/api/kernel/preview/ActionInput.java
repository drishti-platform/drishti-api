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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * One typed input of a service action ({@code handler:} target of an {@link ActionContract}): what a request may carry under that name, and the
 * limits the server checks before the handler sees it. A {@code form:} action has no typed inputs (its form types them).
 *
 * <pre>
 * input:
 *   username: {type: text, required: true, max-length: 64}
 *   roles:    {type: list, required: true, values-from: kernel.roles, max: 50}
 *   password: {type: secret, required: true}
 *   changes:  {type: records, max: 200, of: {username: {type: text, required: true}, roles: {type: list}}}
 * </pre>
 *
 * <p>Types: {@code text}, {@code integer}, {@code number}, {@code boolean}, {@code date} (ISO {@code yyyy-mm-dd}), {@code list} (of text),
 * {@code record} (a mapping typed by {@code of}), and three a form does not have: {@code secret} (text that is never written to a log, the audit,
 * a confirmation, a dry-run answer, a queue entry, a draft, a page's state, an event, a scenario, a model or an agent), {@code file} (an upload
 * handle, or a list of handles when the upload holds several files; {@code from} names the upload contracts it accepts; the server checks owner,
 * contract and life of each before the handler sees it) and {@code records} (a list of records typed by
 * {@code of}, 1 to {@code max}, at most {@value #MAX_RECORDS}: one confirmation never covers more). PREVIEW, as {@link ActionContract}.
 *
 * @param name       the input's name, as the request writes it
 * @param type       one of {@link #TYPES}
 * @param required   whether a request must give it
 * @param values     the closed list of a {@code text} or of a {@code list}'s items (empty: open)
 * @param valuesFrom the published read whose keys are the allowed values ({@code kernel.roles}); the handler checks them (null: none)
 * @param min        the least value of an {@code integer} or {@code number} (null: none)
 * @param max        the greatest value of an {@code integer} or {@code number}; the most items of a {@code list} or {@code records} (null: none)
 * @param maxLength  the most characters of a {@code text} or {@code secret} (null: {@value #TEXT_MAX})
 * @param of         the fields of a {@code record} or of each of {@code records} (empty for other types)
 * @param from       the upload contracts a {@code file} accepts (empty for other types)
 * @param doc        one sentence on the input (may be empty)
 */
public record ActionInput(String name, String type, boolean required, List<String> values, String valuesFrom, BigDecimal min, BigDecimal max,
        Integer maxLength, Map<String, ActionInput> of, List<String> from, String doc) {

    /** The input types. */
    public static final List<String> TYPES = List.of("text", "integer", "number", "boolean", "date", "list", "record", "secret", "file", "records");
    /** The types a field of a {@code record} or of {@code records} may have. */
    public static final Set<String> FIELD_TYPES = Set.of("text", "integer", "number", "boolean", "date", "list");
    /** The keys of one input. */
    public static final Set<String> KEYS = Set.of("type", "required", "values", "values-from", "min", "max", "max-length", "of", "from", "doc");
    /** The most records one request carries, and so one confirmation covers (a bulk change covers at most 200 records per confirmation). */
    public static final int MAX_RECORDS = 200;
    /** The most characters of a text when the input says no {@code max-length}. */
    public static final int TEXT_MAX = 4000;
    /** The most items of a list when the input says no {@code max}. */
    public static final int LIST_MAX = 500;
    /** The most inputs of one action, and fields of one record. */
    public static final int MAX_INPUTS = 50;

    /** An input's name: snake_case, the names both the server and a Sutra's {@code with:} accept (no hyphen: a form field id has none). */
    public static final Pattern NAME = Pattern.compile("^[a-z][a-z0-9_]{0,31}$");
    /** The shape of an upload handle: {@code u-} and at least 32 URL-safe characters (192 random bits and more). Opaque otherwise. */
    public static final Pattern HANDLE = Pattern.compile("^u-[A-Za-z0-9_-]{32,64}$");
    private static final Pattern READ = Pattern.compile("^[a-z][a-z0-9_-]{0,63}(\\.[a-z][a-z0-9_-]{0,63}){1,3}$");

    public ActionInput {
        values = values == null ? List.of() : List.copyOf(values);
        of = of == null ? Map.of() : java.util.Collections.unmodifiableMap(new LinkedHashMap<>(of));
        from = from == null ? List.of() : List.copyOf(from);
        doc = doc == null ? "" : doc;
    }

    /** Whether the value is a secret ({@code secret}). */
    public boolean secret() {
        return "secret".equals(type);
    }

    /**
     * The inputs of an action's {@code input:} mapping, in order. Refuses, with the words, an unknown key, an unknown type, a key the type does not
     * take, a {@code records} without {@code of} or above {@value #MAX_RECORDS}, a nested {@code record}, {@code records}, {@code secret} or
     * {@code file} field, and more than {@value #MAX_INPUTS} inputs.
     */
    public static Map<String, ActionInput> mapOf(Object raw, String where) {
        if (!(raw instanceof Map<?, ?> m) || m.isEmpty()) {
            throw new IllegalArgumentException(where + ": `input` of a handler action is a mapping name -> {type, required?, ...} of at least one input");
        }
        return fields(m, where, true);
    }

    private static Map<String, ActionInput> fields(Map<?, ?> m, String where, boolean top) {
        if (m.size() > MAX_INPUTS) {
            throw new IllegalArgumentException(where + ": at most " + MAX_INPUTS + (top ? " inputs" : " fields"));
        }
        Map<String, ActionInput> out = new LinkedHashMap<>();
        for (Map.Entry<?, ?> e : m.entrySet()) {
            String name = String.valueOf(e.getKey()).strip();
            if (!NAME.matcher(name).matches()) {
                throw new IllegalArgumentException(where + ": input name '" + name + "' is not snake_case (lower case, digits and _, at most 32 characters)");
            }
            out.put(name, one(name, e.getValue(), where + " input " + name, top));
        }
        return out;
    }

    private static ActionInput one(String name, Object raw, String where, boolean top) {
        if (!(raw instanceof Map<?, ?> m)) {
            throw new IllegalArgumentException(where + ": an input is a mapping {type, required?, ...}");
        }
        for (Object k : m.keySet()) {
            if (!KEYS.contains(String.valueOf(k))) {
                throw new IllegalArgumentException(where + ": unknown key '" + k + "' (an input has " + String.join(", ", KEYS.stream().sorted().toList()) + ")");
            }
        }
        String type = m.get("type") == null ? "" : String.valueOf(m.get("type")).strip();
        if (!TYPES.contains(type)) {
            throw new IllegalArgumentException(where + ": `type` is one of " + String.join(", ", TYPES) + " (found '" + type + "')");
        }
        if (!top && !FIELD_TYPES.contains(type)) {
            throw new IllegalArgumentException(where + ": a field of a record is one of " + String.join(", ", FIELD_TYPES.stream().sorted().toList()));
        }
        boolean required = Boolean.TRUE.equals(m.get("required")) || "true".equals(String.valueOf(m.get("required")));
        List<String> values = texts(m.get("values"), where, "values");
        Object vf = m.get("values-from");
        String valuesFrom = vf == null ? null : String.valueOf(vf).strip();
        if (valuesFrom != null && !READ.matcher(valuesFrom).matches()) {
            throw new IllegalArgumentException(where + ": `values-from` names a published read (<module>.<name>), found '" + valuesFrom + "'");
        }
        if ((!values.isEmpty() || valuesFrom != null) && !type.equals("text") && !type.equals("list")) {
            throw new IllegalArgumentException(where + ": `values` and `values-from` are for text and list inputs");
        }
        BigDecimal min = number(m.get("min"), where, "min");
        BigDecimal max = number(m.get("max"), where, "max");
        if (min != null && !type.equals("integer") && !type.equals("number")) {
            throw new IllegalArgumentException(where + ": `min` is for integer and number inputs");
        }
        if (max != null && !List.of("integer", "number", "list", "records").contains(type)) {
            throw new IllegalArgumentException(where + ": `max` is for integer, number, list and records inputs");
        }
        if (type.equals("records")) {
            if (max == null || max.signum() <= 0 || max.compareTo(BigDecimal.valueOf(MAX_RECORDS)) > 0 || max.stripTrailingZeros().scale() > 0) {
                throw new IllegalArgumentException(where + ": a records input says `max`, 1 to " + MAX_RECORDS + " records (one confirmation covers at most "
                        + MAX_RECORDS + ")");
            }
        }
        Integer maxLength = null;
        if (m.get("max-length") != null) {
            if (!type.equals("text") && !type.equals("secret")) {
                throw new IllegalArgumentException(where + ": `max-length` is for text and secret inputs");
            }
            BigDecimal ml = number(m.get("max-length"), where, "max-length");
            if (ml.signum() <= 0 || ml.compareTo(BigDecimal.valueOf(TEXT_MAX)) > 0 || ml.stripTrailingZeros().scale() > 0) {
                throw new IllegalArgumentException(where + ": `max-length` is a whole number 1 to " + TEXT_MAX);
            }
            maxLength = ml.intValue();
        }
        Map<String, ActionInput> of = Map.of();
        if (m.get("of") != null) {
            if (!type.equals("record") && !type.equals("records")) {
                throw new IllegalArgumentException(where + ": `of` is for record and records inputs");
            }
            if (!(m.get("of") instanceof Map<?, ?> om) || om.isEmpty()) {
                throw new IllegalArgumentException(where + ": `of` is a mapping name -> {type, ...} of at least one field");
            }
            of = fields(om, where, false);
        } else if (type.equals("record") || type.equals("records")) {
            throw new IllegalArgumentException(where + ": a " + type + " input says its fields (`of`)");
        }
        List<String> from = texts(m.get("from"), where, "from");
        if (!from.isEmpty() && !type.equals("file")) {
            throw new IllegalArgumentException(where + ": `from` is for file inputs");
        }
        if (type.equals("file") && from.isEmpty()) {
            throw new IllegalArgumentException(where + ": a file input names the upload contracts it accepts (`from`)");
        }
        Object doc = m.get("doc");
        return new ActionInput(name, type, required, values, valuesFrom, min, max, maxLength, of, from, doc == null ? "" : String.valueOf(doc).strip());
    }

    /**
     * Why a request's value does not fit this input (types and limits only, not {@code values-from}: the handler checks those), or null when it
     * fits. The value is as a JSON reader gives it: text, a boolean, a number, a list or a mapping; null is "not given". The words never repeat
     * the value (it may be a secret).
     */
    public String problem(Object value) {
        if (value == null) {
            return required ? "is required" : null;
        }
        return switch (type) {
            case "text", "secret" -> {
                if (!(value instanceof String s)) {
                    yield "is text";
                }
                if (required && s.isBlank()) {
                    yield "is required";
                }
                int most = maxLength == null ? TEXT_MAX : maxLength;
                if (s.length() > most) {
                    yield "is at most " + most + " characters";
                }
                if (!values.isEmpty() && !values.contains(s)) {
                    yield "is one of " + String.join(", ", values);
                }
                yield null;
            }
            case "integer", "number" -> {
                BigDecimal n = value instanceof BigDecimal b ? b : value instanceof Number x ? new BigDecimal(x.toString()) : null;
                if (n == null) {
                    yield "is a number";
                }
                if (type.equals("integer") && n.stripTrailingZeros().scale() > 0) {
                    yield "is a whole number";
                }
                if (min != null && n.compareTo(min) < 0) {
                    yield "is at least " + min.toPlainString();
                }
                if (max != null && n.compareTo(max) > 0) {
                    yield "is at most " + max.toPlainString();
                }
                yield null;
            }
            case "boolean" -> value instanceof Boolean ? null : "is true or false";
            case "date" -> {
                if (!(value instanceof String s)) {
                    yield "is a date (yyyy-mm-dd)";
                }
                try {
                    LocalDate.parse(s);
                    yield null;
                } catch (DateTimeParseException e) {
                    yield "is a date (yyyy-mm-dd)";
                }
            }
            case "list" -> {
                if (!(value instanceof List<?> l)) {
                    yield "is a list";
                }
                int most = max == null ? LIST_MAX : max.intValue();
                if (l.size() > most) {
                    yield "has at most " + most + " items";
                }
                Set<String> seen = new LinkedHashSet<>();
                for (Object o : l) {
                    if (!(o instanceof String s) || s.isBlank() || s.length() > TEXT_MAX) {
                        yield "is a list of text";
                    }
                    if (!values.isEmpty() && !values.contains(s)) {
                        yield "holds only " + String.join(", ", values);
                    }
                    if (!seen.add(s)) {
                        yield "names an item twice";
                    }
                }
                yield null;
            }
            case "record" -> value instanceof Map<?, ?> r ? record(r) : "is a record";
            case "records" -> {
                if (!(value instanceof List<?> l)) {
                    yield "is a list of records";
                }
                if (l.isEmpty()) {
                    yield "holds at least one record";
                }
                if (l.size() > max.intValue()) {
                    yield "holds at most " + max.intValue() + " records";
                }
                yield null;                                                   // each record is checked by recordProblems, addressed records[i].field
            }
            case "file" -> {
                List<?> handles = value instanceof List<?> l ? l : List.of(value);
                if (handles.isEmpty() || handles.size() > 64) {
                    yield "is a file (1 to 64 handles)";
                }
                for (Object h : handles) {
                    if (!(h instanceof String s) || !HANDLE.matcher(s).matches()) {
                        yield "is a file: the handle the upload answered";
                    }
                }
                yield null;
            }
            default -> "has an unknown type";
        };
    }

    /**
     * The problems of each record of a {@code records} value, addressed {@code <name>[i].<field>} (or {@code <name>[i]}): an unknown field, a
     * missing required one, a field's type or limit. Empty when every record fits (or the value is not a list: {@link #problem} says so).
     */
    public List<String[]> recordProblems(Object value) {
        List<String[]> out = new ArrayList<>();
        if (!type.equals("records") || !(value instanceof List<?> l)) {
            return out;
        }
        for (int i = 0; i < l.size(); i++) {
            String at = name + "[" + i + "]";
            if (!(l.get(i) instanceof Map<?, ?> r)) {
                out.add(new String[] {at, "is a record"});
                continue;
            }
            for (Object k : r.keySet()) {
                if (!of.containsKey(String.valueOf(k))) {
                    out.add(new String[] {at + "." + k, "is not a field of " + name + " (it has " + String.join(", ", of.keySet()) + ")"});
                }
            }
            for (ActionInput f : of.values()) {
                String why = f.problem(r.get(f.name()));
                if (why != null) {
                    out.add(new String[] {at + "." + f.name(), why});
                }
            }
        }
        return out;
    }

    private String record(Map<?, ?> r) {
        for (Object k : r.keySet()) {
            if (!of.containsKey(String.valueOf(k))) {
                return "has no field " + k;
            }
        }
        for (ActionInput f : of.values()) {
            String why = f.problem(r.get(f.name()));
            if (why != null) {
                return "field " + f.name() + " " + why;
            }
        }
        return null;
    }

    private static List<String> texts(Object v, String where, String key) {
        if (v == null) {
            return List.of();
        }
        if (!(v instanceof List<?> l)) {
            throw new IllegalArgumentException(where + ": `" + key + "` is a list of text");
        }
        Set<String> out = new LinkedHashSet<>();
        for (Object o : l) {
            String s = o == null ? "" : String.valueOf(o).strip();
            if (s.isEmpty() || !out.add(s)) {
                throw new IllegalArgumentException(where + ": `" + key + "` holds an empty or repeated entry");
            }
        }
        return List.copyOf(out);
    }

    private static BigDecimal number(Object v, String where, String key) {
        if (v == null) {
            return null;
        }
        try {
            return new BigDecimal(String.valueOf(v).strip());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(where + ": `" + key + "` is a number");
        }
    }
}
