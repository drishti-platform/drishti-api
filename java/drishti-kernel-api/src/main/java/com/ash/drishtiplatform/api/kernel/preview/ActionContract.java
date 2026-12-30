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
 * @param job      a {@code job} action's run keys ({@link Job}: timeout, changes, cancel, watch, output, result, resources); null for any other mode
 * @param upload   an {@code upload} action's keys ({@link Upload}: accept, max-bytes, max-files, scan, keep); null for any other mode
 * @param once     the label of a value the action shows the person exactly once ({@code once:}, plain text 1 to 80 characters: a new API
 *                 token's text); null when it shows none. Only with {@code mode: write}, a {@code handler:} target, {@code approval: none} and
 *                 no {@code records} input; any other combination is refused at load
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
 *
 * <p>Level 1.13 (KV-D1 D1-10, D1-11, amended by KG-2): a {@code job} is a handler action that takes long; its start answers a run id, its
 * progress is the read {@code kernel.job-runs}, it declares a {@code timeout} (refused without one), takes no {@code secret} (a queue would hold
 * it) and is never repeated. An {@code upload} has no target: the server keeps the bytes for {@code keep} and answers a handle that a
 * {@code file} input of another action names ({@code from:}); every ending of {@code accept} has a content sniffer on the server
 * ({@link #SNIFFED}), "accept anything" does not exist.
 * <pre>
 *   - { id: loads.run, title: Load a file, mode: job, handler: loads.run, changes: true, timeout: 2h,
 *       input: { file: {type: file, from: [loads.file], required: true} }, requires: [data-admin], confirm: "Load this file into the lake",
 *       cancel: [data-admin], watch: [data-admin], output: { rows: integer, table: text } }
 *   - { id: loads.file, title: A file to load, mode: upload, accept: [.jsonl, .gz, .zip], max-bytes: 2000000000, max-files: 1,
 *       scan: none, keep: 24h, requires: [data-admin] }
 * </pre>
 */
public record ActionContract(String id, String title, String about, String kind, String sutra, String panel, List<String> input,
        List<String> requires, String confirm, int approval, String audit, String mode, String handler, Map<String, ActionInput> inputs,
        List<String> approveRequires, Job job, Upload upload, String once) {

    /** The keys of one action, as {@code module.yaml} writes them. */
    public static final Set<String> KEYS = Set.of("id", "title", "about", "kind", "form", "handler", "mode", "input", "requires", "approve-requires",
            "confirm", "approval", "audit", "timeout", "changes", "cancel", "watch", "output", "result", "resources", "accept", "max-bytes",
            "max-files", "scan", "keep", "once");
    /** The keys only a {@code job} takes. */
    public static final Set<String> JOB_KEYS = Set.of("timeout", "changes", "cancel", "watch", "output", "result", "resources");
    /** The keys only an {@code upload} takes. */
    public static final Set<String> UPLOAD_KEYS = Set.of("accept", "max-bytes", "max-files", "scan", "keep");
    /** The modes (level 1.13 serves all four). */
    public static final List<String> MODES = List.of("write", "compute", "job", "upload");
    /**
     * The file endings the server sniffs by content (an {@code accept} ending outside this list is refused at load: KG-2 fix 8). The server's
     * sniffer table holds exactly these (a test of the server compares the two).
     */
    public static final List<String> SNIFFED = List.of(".csv", ".tsv", ".txt", ".json", ".jsonl", ".ndjson", ".parquet", ".gz", ".zip", ".xlsx",
            ".pdf", ".png", ".jpg", ".jpeg");
    /** The media types an {@code accept} may name, each with the ending whose sniffer checks it. */
    public static final Map<String, String> MEDIA_TYPES = Map.ofEntries(Map.entry("text/csv", ".csv"), Map.entry("text/tab-separated-values", ".tsv"),
            Map.entry("text/plain", ".txt"), Map.entry("application/json", ".json"), Map.entry("application/x-ndjson", ".jsonl"),
            Map.entry("application/vnd.apache.parquet", ".parquet"), Map.entry("application/gzip", ".gz"), Map.entry("application/zip", ".zip"),
            Map.entry("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", ".xlsx"), Map.entry("application/pdf", ".pdf"),
            Map.entry("image/png", ".png"), Map.entry("image/jpeg", ".jpg"));
    /** The most entries of an {@code accept} list, and files of one upload field. */
    public static final int MAX_ACCEPT = 16;
    public static final int MAX_FILES = 64;
    /** The resource classes a job may name (the budgets of the Jobs design; S16 admits by person and contract only). */
    public static final List<String> RESOURCES = List.of("light", "io", "heavy", "worker");
    /** The types of a job's {@code output:} record. */
    public static final Set<String> OUTPUT_TYPES = Set.of("text", "integer", "number", "boolean", "date", "timestamp", "list");
    /** The approval words, by count. */
    public static final List<String> APPROVALS = List.of("none", "one", "two");
    /** The most characters of a {@code once} label. */
    public static final int ONCE_MAX = 80;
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
        confirm = confirm == null ? "" : confirm;
    }

    /** A form action, as the first actions were declared: mode {@code write}, no handler, the approvers those who may use it. */
    public ActionContract(String id, String title, String about, String kind, String sutra, String panel, List<String> input, List<String> requires,
            String confirm, int approval, String audit) {
        this(id, title, about, kind, sutra, panel, input, requires, confirm, approval, audit, "write", null, Map.of(), List.of(), null, null, null);
    }

    /** A form, write or compute action as level 1.12 declared them (no job or upload keys). */
    public ActionContract(String id, String title, String about, String kind, String sutra, String panel, List<String> input, List<String> requires,
            String confirm, int approval, String audit, String mode, String handler, Map<String, ActionInput> inputs, List<String> approveRequires) {
        this(id, title, about, kind, sutra, panel, input, requires, confirm, approval, audit, mode, handler, inputs, approveRequires, null, null, null);
    }

    /** Any action that shows no value once (level 1.13 before {@code once:}). */
    public ActionContract(String id, String title, String about, String kind, String sutra, String panel, List<String> input, List<String> requires,
            String confirm, int approval, String audit, String mode, String handler, Map<String, ActionInput> inputs, List<String> approveRequires,
            Job job, Upload upload) {
        this(id, title, about, kind, sutra, panel, input, requires, confirm, approval, audit, mode, handler, inputs, approveRequires, job, upload, null);
    }

    /** Whether the action shows a value once ({@code once:}). */
    public boolean showsOnce() {
        return once != null;
    }

    /**
     * A job's run keys.
     *
     * @param timeout   how long a run may take before it is failed (required; the site's {@code drishti.jobs.max-timeout} caps it)
     * @param changes   whether a run changes data: then a person confirms the start with the server's words and a token, and approvals apply
     * @param cancel    roles of which a person must hold one to cancel another's run (the starter and an administrator always may)
     * @param watch     roles of which a person must hold one to see others' runs (the starter and an administrator always do)
     * @param output    the typed record a run answers ({@code name: type}); keys a handler gives beyond it are dropped
     * @param result    a published table the run writes to, named for the reader (may be null)
     * @param resources the resource class ({@link #RESOURCES}); {@code light} when absent
     */
    public record Job(java.time.Duration timeout, boolean changes, List<String> cancel, List<String> watch, Map<String, String> output, String result,
            String resources) {
        public Job {
            cancel = cancel == null ? List.of() : List.copyOf(cancel);
            watch = watch == null ? List.of() : List.copyOf(watch);
            output = output == null ? Map.of() : java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(output));
            resources = resources == null || resources.isBlank() ? "light" : resources;
        }
    }

    /**
     * An upload's keys.
     *
     * @param accept   the endings ({@code .jsonl}) and media types ({@code application/gzip}) taken, 1 to {@value #MAX_ACCEPT}, each sniffed by content
     * @param maxBytes the most bytes of one file (the site ceiling {@code drishti.sources.max-file-mb} cuts it)
     * @param maxFiles how many files one field holds (1 to {@value #MAX_FILES})
     * @param scan     {@code none} or {@code required} (a scanner installed on the server; without one every upload is refused)
     * @param keep     how long the bytes and the handle live unless an action uses them first
     */
    public record Upload(List<String> accept, long maxBytes, int maxFiles, String scan, java.time.Duration keep) {
        public Upload {
            accept = List.copyOf(accept);
        }

        /** The endings the contract takes, media types read as their ending ({@code application/gzip} as {@code .gz}). */
        public List<String> endings() {
            Set<String> out = new LinkedHashSet<>();
            for (String a : accept) {
                out.add(a.startsWith(".") ? a : MEDIA_TYPES.get(a));
            }
            return List.copyOf(out);
        }

        /** Whether the scan hook must pass before a handle exists. */
        public boolean scanRequired() {
            return "required".equals(scan);
        }
    }

    /** The approval in words: none, one or two. */
    public String approvalWord() {
        return APPROVALS.get(approval);
    }

    /** {@code <sutra>#<panel>}, as the manifest writes it; null for a handler action. */
    public String form() {
        return handler == null && sutra != null ? sutra + "#" + panel : null;
    }

    /** Whether the action runs a service handler ({@code handler:}) rather than a record edit through a form. */
    public boolean serviceAction() {
        return handler != null;
    }

    /** Whether the action is a {@code job}. */
    public boolean isJob() {
        return "job".equals(mode);
    }

    /** Whether the action is an {@code upload} (no target: the server keeps bytes and answers a handle). */
    public boolean isUpload() {
        return "upload".equals(mode);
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
        String mode = m.get("mode") == null ? "write" : String.valueOf(m.get("mode")).strip();
        if (!MODES.contains(mode)) {
            throw new IllegalArgumentException(at + ": `mode` is write, compute, job or upload (found " + mode + ")");
        }
        for (Object k : m.keySet()) {
            String key = String.valueOf(k);
            if (JOB_KEYS.contains(key) && !mode.equals("job")) {
                throw new IllegalArgumentException(at + ": `" + key + "` is a key of a job action (mode job)");
            }
            if (UPLOAD_KEYS.contains(key) && !mode.equals("upload")) {
                throw new IllegalArgumentException(at + ": `" + key + "` is a key of an upload action (mode upload)");
            }
        }
        List<String> requires = names(m.get("requires"), at, "requires", ROLE, false);
        Object ap = m.get("approval");
        int approval = ap == null ? 0 : APPROVALS.indexOf(String.valueOf(ap).strip());
        if (approval < 0) {
            throw new IllegalArgumentException(at + ": `approval` is none, one or two (found " + ap + ")");
        }
        String audit = m.get("audit") == null ? null : text(m, "audit", at, NAME, "lower case, digits and -");
        String about = m.get("about") == null ? "" : String.valueOf(m.get("about")).strip();
        if (mode.equals("upload")) {
            return upload(m, id, at, title, about, requires, approval, audit);
        }
        String once = null;
        if (m.containsKey("once")) {
            once = m.get("once") == null ? "" : String.valueOf(m.get("once")).strip();
            if (once.isEmpty() || once.length() > ONCE_MAX || once.chars().anyMatch(Character::isISOControl)) {
                throw new IllegalArgumentException(at + ": `once` is the label of the value shown once, plain text of 1 to " + ONCE_MAX + " characters");
            }
            if (!mode.equals("write") || !m.containsKey("handler") || approval > 0) {
                throw new IllegalArgumentException(at + ": a value shown once comes only from a write with a `handler` and `approval: none` "
                        + "(a job, a compute, a form or a waiting request would never show it, or would have to keep it)");
            }
        }
        boolean byForm = m.containsKey("form");
        if (byForm == m.containsKey("handler")) {
            throw new IllegalArgumentException(at + ": an action has exactly one target: `form` (a record edit) or `handler` (a service action)");
        }
        String confirm = text(m, "confirm", at, null, null);
        List<String> approvers = names(m.get("approve-requires"), at, "approve-requires", ROLE, false);
        if (mode.equals("compute") && approval > 0) {
            throw new IllegalArgumentException(at + ": a compute action changes nothing and asks for no approval");
        }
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
                    approvers, null, null);
        }
        String handler = text(m, "handler", at, ID, "dotted lower-case words such as identity.users.set-roles");
        String kind = m.get("kind") == null ? null : text(m, "kind", at, NAME, "a record kind (lower case, digits and -)");
        Map<String, ActionInput> inputs = mode.equals("job") && m.get("input") == null ? Map.of() : ActionInput.mapOf(m.get("input"), at);
        boolean secret = inputs.values().stream().anyMatch(ActionInput::secret);
        if (secret && approval > 0) {
            throw new IllegalArgumentException(at + ": an action with a secret input asks for no approval (a waiting request would keep the secret)");
        }
        if (mode.equals("compute") && secret) {
            throw new IllegalArgumentException(at + ": a compute action takes no secret");
        }
        Job job = null;
        if (mode.equals("job")) {
            if (secret) {
                throw new IllegalArgumentException(at + ": a job takes no secret input (a waiting run would keep it)");
            }
            job = job(m, at);
            if (!job.changes() && approval > 0) {
                throw new IllegalArgumentException(at + ": a job that changes nothing (changes: false) asks for no approval");
            }
        }
        if (once != null && inputs.values().stream().anyMatch(i -> i.type().equals("records"))) {
            throw new IllegalArgumentException(at + ": an action with a `records` input shows no value once");
        }
        return new ActionContract(id, title, about, kind, null, null, List.copyOf(inputs.keySet()), requires, confirm, approval, audit, mode, handler,
                inputs, approvers, job, null, once);
    }

    private static Job job(Map<?, ?> m, String at) {
        if (m.get("timeout") == null) {
            throw new IllegalArgumentException(at + ": a job declares its `timeout` (such as 20m or 2h): a run that never ends is not offered");
        }
        java.time.Duration timeout = duration(m.get("timeout"), at, "timeout");
        Object ch = m.get("changes");
        if (ch != null && !(ch instanceof Boolean)) {
            throw new IllegalArgumentException(at + ": `changes` is true or false");
        }
        List<String> cancel = names(roles(m.get("cancel")), at, "cancel", ROLE, false);
        List<String> watch = names(roles(m.get("watch")), at, "watch", ROLE, false);
        Map<String, String> output = new java.util.LinkedHashMap<>();
        if (m.get("output") != null) {
            if (!(m.get("output") instanceof Map<?, ?> o) || o.isEmpty() || o.size() > MAX_INPUT) {
                throw new IllegalArgumentException(at + ": `output` is a mapping name -> type of 1 to " + MAX_INPUT + " keys");
            }
            for (Map.Entry<?, ?> e : o.entrySet()) {
                String k = String.valueOf(e.getKey()).strip();
                String t = String.valueOf(e.getValue()).strip();
                if (!FIELD.matcher(k).matches()) {
                    throw new IllegalArgumentException(at + ": `output` key '" + k + "' is not lower case, digits, _ and -");
                }
                if (!OUTPUT_TYPES.contains(t)) {
                    throw new IllegalArgumentException(at + ": `output` " + k + " has the type " + t + " (one of " + String.join(", ", OUTPUT_TYPES.stream().sorted().toList()) + ")");
                }
                output.put(k, t);
            }
        }
        String result = m.get("result") == null ? null : text(m, "result", at, ID, "a published table such as loads.history");
        String resources = m.get("resources") == null ? "light" : String.valueOf(m.get("resources")).strip();
        if (!RESOURCES.contains(resources)) {
            throw new IllegalArgumentException(at + ": `resources` is " + String.join(", ", RESOURCES) + " (found " + resources + ")");
        }
        return new Job(timeout, Boolean.TRUE.equals(ch), cancel, watch, output, result, resources);
    }

    private static ActionContract upload(Map<?, ?> m, String id, String at, String title, String about, List<String> requires, int approval, String audit) {
        for (String k : List.of("form", "handler", "input", "approve-requires", "kind", "once")) {
            if (m.containsKey(k)) {
                throw new IllegalArgumentException(at + ": an upload has no `" + k + "`: it keeps the bytes and answers a handle that another action's file input names");
            }
        }
        if (approval > 0) {
            throw new IllegalArgumentException(at + ": an upload asks for no approval (the action that uses the file does)");
        }
        if (!(m.get("accept") instanceof List<?> acc) || acc.isEmpty() || acc.size() > MAX_ACCEPT) {
            throw new IllegalArgumentException(at + ": `accept` lists 1 to " + MAX_ACCEPT + " endings (.jsonl) or media types (application/gzip)");
        }
        Set<String> accept = new LinkedHashSet<>();
        for (Object o : acc) {
            String a = o == null ? "" : String.valueOf(o).strip().toLowerCase(java.util.Locale.ROOT);
            if (a.startsWith(".")) {
                if (!SNIFFED.contains(a)) {
                    throw new IllegalArgumentException(at + ": `accept` names " + a + ", which the server cannot check by content (it checks "
                            + String.join(", ", SNIFFED) + ")");
                }
            } else if (!MEDIA_TYPES.containsKey(a)) {
                throw new IllegalArgumentException(at + ": `accept` names '" + a + "', which is no ending and no media type the server checks by content"
                        + (a.endsWith("/*") || a.equals("*") ? " (accept anything does not exist)" : ""));
            }
            if (!accept.add(a)) {
                throw new IllegalArgumentException(at + ": `accept` names " + a + " twice");
            }
        }
        long maxBytes = whole(m.get("max-bytes"), at, "max-bytes", 1, Long.MAX_VALUE);
        int maxFiles = m.get("max-files") == null ? 1 : (int) whole(m.get("max-files"), at, "max-files", 1, MAX_FILES);
        String scan = m.get("scan") == null ? "none" : String.valueOf(m.get("scan")).strip();
        if (!scan.equals("none") && !scan.equals("required")) {
            throw new IllegalArgumentException(at + ": `scan` is none or required (found " + scan + ")");
        }
        if (m.get("keep") == null) {
            throw new IllegalArgumentException(at + ": an upload says how long the file is kept (`keep`, such as 24h)");
        }
        java.time.Duration keep = duration(m.get("keep"), at, "keep");
        String confirm = m.get("confirm") == null ? "" : String.valueOf(m.get("confirm")).strip();
        return new ActionContract(id, title, about, null, null, null, List.of(), requires, confirm, 0, audit, "upload", null, Map.of(), List.of(), null,
                new Upload(List.copyOf(accept), maxBytes, maxFiles, scan, keep));
    }

    private static Object roles(Object v) {
        return v instanceof String s ? List.of(s) : v;
    }

    private static long whole(Object v, String at, String key, long least, long most) {
        long n;
        if (v instanceof Number x && x.doubleValue() == Math.rint(x.doubleValue())) {
            n = x.longValue();
        } else {
            throw new IllegalArgumentException(at + ": `" + key + "` is a whole number");
        }
        if (n < least || n > most) {
            throw new IllegalArgumentException(at + ": `" + key + "` is from " + least + " to " + most);
        }
        return n;
    }

    private static final Pattern DURATION = Pattern.compile("^([1-9][0-9]{0,6})(s|m|h|d)$");

    /** A duration as a manifest writes it: a whole number and s, m, h or d ({@code 90s}, {@code 20m}, {@code 2h}, {@code 7d}). */
    public static java.time.Duration duration(Object v, String at, String key) {
        String s = v == null ? "" : String.valueOf(v).strip();
        var d = DURATION.matcher(s);
        if (!d.matches()) {
            throw new IllegalArgumentException(at + ": `" + key + "` is a whole number and s, m, h or d (such as 20m or 24h), found '" + s + "'");
        }
        long n = Long.parseLong(d.group(1));
        return switch (d.group(2)) {
            case "s" -> java.time.Duration.ofSeconds(n);
            case "m" -> java.time.Duration.ofMinutes(n);
            case "h" -> java.time.Duration.ofHours(n);
            default -> java.time.Duration.ofDays(n);
        };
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
