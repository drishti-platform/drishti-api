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
 * @param kind     the record kind it changes (optional for a handler action: null when not written)
 * @param sutra    the Sutra of the form it goes through ({@code form: <sutra>#<panel>}); null for a handler action
 * @param panel    the panel of that form; null for a handler action
 * @param input    the form's field ids the action takes, in order (1 to 50), or a handler action's input names; a request naming any other is refused
 * @param requires the roles of which a person must hold one (empty: the form's own roles decide)
 * @param confirm  the words the host shows above the server's summary before a person confirms
 * @param approval the approvals it needs: 0, 1 or 2 ({@code none}, {@code one}, {@code two}); equal to the form's {@code save.approval}
 * @param audit    the name its audit events carry (the id when absent)
 * @param mode     {@code write} (the default) or {@code compute} (a handler that changes nothing: no confirmation, no approval); {@code job} and
 *                 {@code upload} are read and refused: they come with level 1.13
 * @param handler  the {@link ActionHandler#id} of a service action ({@code handler: identity.users.set-roles}), or null for a form action;
 *                 an action has exactly one target, {@code form:} or {@code handler:}
 * @param inputs   a handler action's typed inputs by name ({@link ActionInput}), in order; empty for a form action (its form types them)
 * @param approveRequires the roles of which an approver must hold one ({@code approve-requires}; the action's {@code requires} when absent)
 *
 * <p>A service action (the KV-D1 design, D1-2 to D1-7):
 * <pre>
 *   - id: kernel.users.set-roles
 *     title: Change a user's roles
 *     handler: identity.users.set-roles
 *     input: { username: {type: text, required: true}, roles: {type: list, required: true, values-from: kernel.roles} }
 *     requires: [admin]
 *     confirm: "Change the roles of this user"
 *     approval: one
 * </pre>
 * A handler action with a {@code secret} input asks for no approval (a waiting request would have to keep it).
 */
public record ActionContract(String id, String title, String about, String kind, String sutra, String panel, List<String> input,
        List<String> requires, String confirm, int approval, String audit, String mode, String handler, Map<String, ActionInput> inputs,
        List<String> approveRequires) {

    /** The keys of one action, as {@code module.yaml} writes them. */
    public static final Set<String> KEYS = Set.of("id", "title", "about", "kind", "form", "handler", "mode", "input", "requires", "approve-requires",
            "confirm", "approval", "audit");
    /** The modes: {@code write} and {@code compute} are served; {@code job} and {@code upload} are read and refused until level 1.13. */
    public static final List<String> MODES = List.of("write", "compute", "job", "upload");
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
        mode = mode == null || mode.isBlank() ? "write" : mode;
        inputs = inputs == null ? Map.of() : java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(inputs));
        approveRequires = approveRequires == null || approveRequires.isEmpty() ? requires : List.copyOf(approveRequires);
    }

    /** A form action, as the first actions were declared: mode {@code write}, no handler, the approvers those who may use it. */
    public ActionContract(String id, String title, String about, String kind, String sutra, String panel, List<String> input, List<String> requires,
            String confirm, int approval, String audit) {
        this(id, title, about, kind, sutra, panel, input, requires, confirm, approval, audit, "write", null, Map.of(), List.of());
    }

    /** The approval in words: none, one or two. */
    public String approvalWord() {
        return APPROVALS.get(approval);
    }

    /** {@code <sutra>#<panel>}, as the manifest writes it; null for a handler action. */
    public String form() {
        return handler == null ? sutra + "#" + panel : null;
    }

    /** Whether the action runs a service handler ({@code handler:}) rather than a record edit through a form. */
    public boolean serviceAction() {
        return handler != null;
    }

    /** The names of its {@code secret} inputs (empty for a form action). */
    public List<String> secretInputs() {
        return inputs.values().stream().filter(ActionInput::secret).map(ActionInput::name).toList();
    }

    /** Whether one of its inputs has the type ({@code records}, {@code file}, {@code secret}). */
    public boolean takes(String type) {
        return inputs.values().stream().anyMatch(i -> i.type().equals(type));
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
            throw new IllegalArgumentException(where + ": `actions` is a list of actions ({id, title, form or handler, input, confirm, ...})");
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
            throw new IllegalArgumentException(where + ": an action is a mapping {id, title, form or handler, input, confirm, ...}");
        }
        for (Object k : m.keySet()) {
            if (!KEYS.contains(String.valueOf(k))) {
                throw new IllegalArgumentException(where + ": unknown key '" + k + "' (an action has " + String.join(", ", KEYS.stream().sorted().toList()) + ")");
            }
        }
        String id = text(m, "id", where, ID, "dotted lower-case words such as var-limit.explain-breach");
        String at = where + " (" + id + ")";
        String title = text(m, "title", at, null, null);
        boolean byForm = m.containsKey("form");
        if (byForm == m.containsKey("handler")) {
            throw new IllegalArgumentException(at + ": an action has exactly one target: `form` (a record edit) or `handler` (a service action)");
        }
        String mode = m.get("mode") == null ? "write" : String.valueOf(m.get("mode")).strip();
        if (!MODES.contains(mode)) {
            throw new IllegalArgumentException(at + ": `mode` is write or compute (found " + mode + ")");
        }
        if (mode.equals("job") || mode.equals("upload")) {
            throw new IllegalArgumentException(at + ": mode " + mode + " comes with level 1.13");
        }
        String confirm = text(m, "confirm", at, null, null);
        List<String> requires = names(m.get("requires"), at, "requires", ROLE, false);
        List<String> approvers = names(m.get("approve-requires"), at, "approve-requires", ROLE, false);
        Object ap = m.get("approval");
        int approval = ap == null ? 0 : APPROVALS.indexOf(String.valueOf(ap).strip());
        if (approval < 0) {
            throw new IllegalArgumentException(at + ": `approval` is none, one or two (found " + ap + ")");
        }
        if (mode.equals("compute") && approval > 0) {
            throw new IllegalArgumentException(at + ": a compute action changes nothing and asks for no approval");
        }
        String audit = m.get("audit") == null ? null : text(m, "audit", at, NAME, "lower case, digits and -");
        String about = m.get("about") == null ? "" : String.valueOf(m.get("about")).strip();
        if (byForm) {
            if (!mode.equals("write")) {
                throw new IllegalArgumentException(at + ": a form action is a write (mode " + mode + " needs a handler)");
            }
            String kind = text(m, "kind", at, NAME, "a record kind (lower case, digits and -)");
            String form = text(m, "form", at, FORM, "<sutra>#<panel>, the form with save: the action goes through");
            var f = FORM.matcher(form);
            f.matches();
            List<String> input = names(m.get("input"), at, "input", FIELD, true);
            if (input.size() > MAX_INPUT) {
                throw new IllegalArgumentException(at + ": `input` names at most " + MAX_INPUT + " fields");
            }
            return new ActionContract(id, title, about, kind, f.group(1), f.group(2), input, requires, confirm, approval, audit, mode, null, Map.of(),
                    approvers);
        }
        String handler = text(m, "handler", at, ID, "dotted lower-case words such as identity.users.set-roles");
        String kind = m.get("kind") == null ? null : text(m, "kind", at, NAME, "a record kind (lower case, digits and -)");
        Map<String, ActionInput> inputs = ActionInput.mapOf(m.get("input"), at);
        boolean secret = inputs.values().stream().anyMatch(ActionInput::secret);
        if (secret && approval > 0) {
            throw new IllegalArgumentException(at + ": an action with a secret input asks for no approval (a waiting request would keep the secret)");
        }
        if (mode.equals("compute") && secret) {
            throw new IllegalArgumentException(at + ": a compute action takes no secret");
        }
        return new ActionContract(id, title, about, kind, null, null, List.copyOf(inputs.keySet()), requires, confirm, approval, audit, mode, handler,
                inputs, approvers);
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
