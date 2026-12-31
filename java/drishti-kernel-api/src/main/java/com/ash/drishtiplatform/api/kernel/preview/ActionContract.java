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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * One action a module offers ({@code actions:} in its {@code module.yaml}): a named, reviewable change a screen or a generated application may
 * ask for, and the only way such a screen writes. The server maps it onto the write-back front door: the form named by {@link #form} (a Sutra
 * form with {@code save:}) decides where the change goes, which fields it may carry, the field roles and masks, the reason and the approvals;
 * the action only narrows that (the fields it takes, the roles it needs) and names the words a person confirms. The JSON Schema of the key is
 * {@code spec/module/actions.schema.json}. PREVIEW (this package): the type may change in a minor release until the applications level is released.
 *
 * <pre>
 * actions:
 *   - id: var-limit.explain-breach
 *     title: Record a breach explanation
 *     kind: var-limit
 *     form: var-limit#explain
 *     input: [explanation]
 *     requires: [risk-manager]
 *     confirm: "Record this explanation on the limit's record"
 *     approval: none
 *     audit: limit-explanation
 * </pre>
 *
 * @param id       the action's id: dotted lower-case words ({@code var-limit.explain-breach}), unique on the server
 * @param title    what a person reads on the button and in the list of actions
 * @param about    one sentence on what the action does (may be empty)
 * @param kind     the record kind it changes
 * @param sutra    the Sutra of the form it goes through ({@code form: <sutra>#<panel>})
 * @param panel    the panel of that form
 * @param input    the form's field ids the action takes, in order (1 to 50); a request naming any other field is refused
 * @param requires the roles of which a person must hold one (empty: the form's own roles decide)
 * @param confirm  the words the host shows above the server's summary before a person confirms
 * @param approval the approvals it needs: 0, 1 or 2 ({@code none}, {@code one}, {@code two}); equal to the form's {@code save.approval}
 * @param audit    the name its audit events carry (the id when absent)
 */
public record ActionContract(String id, String title, String about, String kind, String sutra, String panel, List<String> input,
        List<String> requires, String confirm, int approval, String audit) {

    /** The keys of one action, as {@code module.yaml} writes them. */
    public static final Set<String> KEYS = Set.of("id", "title", "about", "kind", "form", "input", "requires", "confirm", "approval", "audit");
    /** The approval words, by count. */
    public static final List<String> APPROVALS = List.of("none", "one", "two");
    /** The most fields an action takes. */
    public static final int MAX_INPUT = 50;

    private static final Pattern ID = Pattern.compile("^[a-z][a-z0-9-]{0,63}(\\.[a-z][a-z0-9-]{0,63}){1,3}$");
    private static final Pattern NAME = Pattern.compile("^[a-z][a-z0-9-]{0,63}$");
    private static final Pattern FIELD = Pattern.compile("^[a-z][a-z0-9_-]{0,63}$");
    private static final Pattern ROLE = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9_.:-]{0,63}$");
    private static final Pattern FORM = Pattern.compile("^([a-z][a-z0-9-]{0,63})#([a-z][a-z0-9-]{0,63})$");

    public ActionContract {
        about = about == null ? "" : about;
        input = List.copyOf(input);
        requires = requires == null ? List.of() : List.copyOf(requires);
        audit = audit == null || audit.isBlank() ? id : audit;
    }

    /** The approval in words: none, one or two. */
    public String approvalWord() {
        return APPROVALS.get(approval);
    }

    /** {@code <sutra>#<panel>}, as the manifest writes it. */
    public String form() {
        return sutra + "#" + panel;
    }

    /**
     * The actions of a manifest's {@code actions:} value (null or absent: none). Refuses, with the words, anything the schema refuses: an
     * unknown key, a missing or malformed id, title, kind, form, input or confirm, an approval other than none, one or two, a repeated id
     * or a repeated input field.
     *
     * @param raw   the {@code actions:} value as YAML reads it (a list of mappings)
     * @param where the manifest, in words, for the message
     */
    public static List<ActionContract> listOf(Object raw, String where) {
        if (raw == null) {
            return List.of();
        }
        if (!(raw instanceof List<?> items)) {
            throw new IllegalArgumentException(where + ": `actions` is a list of actions ({id, title, kind, form, input, confirm, ...})");
        }
        List<ActionContract> out = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < items.size(); i++) {
            ActionContract a = one(items.get(i), where + ": actions[" + i + "]");
            if (!ids.add(a.id())) {
                throw new IllegalArgumentException(where + ": action '" + a.id() + "' is declared twice");
            }
            out.add(a);
        }
        return List.copyOf(out);
    }

    private static ActionContract one(Object raw, String where) {
        if (!(raw instanceof Map<?, ?> m)) {
            throw new IllegalArgumentException(where + ": an action is a mapping {id, title, kind, form, input, confirm, ...}");
        }
        for (Object k : m.keySet()) {
            if (!KEYS.contains(String.valueOf(k))) {
                throw new IllegalArgumentException(where + ": unknown key '" + k + "' (an action has " + String.join(", ", KEYS.stream().sorted().toList()) + ")");
            }
        }
        String id = text(m, "id", where, ID, "dotted lower-case words such as var-limit.explain-breach");
        String at = where + " (" + id + ")";
        String title = text(m, "title", at, null, null);
        String kind = text(m, "kind", at, NAME, "a record kind (lower case, digits and -)");
        String form = text(m, "form", at, FORM, "<sutra>#<panel>, the form with save: the action goes through");
        var f = FORM.matcher(form);
        f.matches();
        String confirm = text(m, "confirm", at, null, null);
        List<String> input = names(m.get("input"), at, "input", FIELD, true);
        if (input.size() > MAX_INPUT) {
            throw new IllegalArgumentException(at + ": `input` names at most " + MAX_INPUT + " fields");
        }
        List<String> requires = names(m.get("requires"), at, "requires", ROLE, false);
        Object ap = m.get("approval");
        int approval = ap == null ? 0 : APPROVALS.indexOf(String.valueOf(ap).strip());
        if (approval < 0) {
            throw new IllegalArgumentException(at + ": `approval` is none, one or two (found " + ap + ")");
        }
        String audit = m.get("audit") == null ? null : text(m, "audit", at, NAME, "lower case, digits and -");
        Object about = m.get("about");
        return new ActionContract(id, title, about == null ? "" : String.valueOf(about).strip(), kind, f.group(1), f.group(2), input, requires,
                confirm, approval, audit);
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

    private static List<String> names(Object v, String where, String key, Pattern p, boolean required) {
        if (v == null && !required) {
            return List.of();
        }
        if (!(v instanceof List<?> l) || (required && l.isEmpty())) {
            throw new IllegalArgumentException(where + ": `" + key + "` is a list" + (required ? " of at least one name" : " of names"));
        }
        Set<String> out = new LinkedHashSet<>();
        for (Object o : l) {
            String s = o == null ? "" : String.valueOf(o).strip();
            if (!p.matcher(s).matches()) {
                throw new IllegalArgumentException(where + ": `" + key + "` entry '" + s + "' is not a name");
            }
            if (!out.add(s)) {
                throw new IllegalArgumentException(where + ": `" + key + "` names '" + s + "' twice");
            }
        }
        return List.copyOf(out);
    }
}
