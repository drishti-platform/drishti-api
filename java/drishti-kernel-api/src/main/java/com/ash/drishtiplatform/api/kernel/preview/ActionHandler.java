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
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A service action: what runs when a person confirms an action whose contract names this handler ({@code handler: <id>} in a module's
 * {@code actions:}, {@link ActionContract}). The server's one action pipeline calls it; nothing else does. In order: the server resolves the
 * action as offered to the person and reads the request against the declared inputs ({@link ActionInput}: names, types, limits); then
 * {@link #check} as the person (every rule of the service, self-guards included); then {@link #summary}, the words the person confirms; then,
 * after the confirmation (and the approvals, when the contract asks for them), {@link #check} again and {@link #apply}. When an approver decides,
 * {@link #check} runs once more with the requester's rights as they are then.
 *
 * <p><b>Secrets.</b> A {@code secret} input reaches {@link #check} and {@link #apply} only; a handler never puts one in a problem, a summary, an
 * outcome's words or output, a log line or an exception message. {@link Input#toString} names the inputs, never a value.
 *
 * <p>A handler is a bean of a capability or a Java module. It is offered only while its own module's manifest declares an action naming it
 * ({@link #owner}): another module's contract naming it is not offered, so no manifest re-publishes a handler with looser rules. A handler no
 * manifest names is never called. PREVIEW, as {@link ActionContract}.
 */
public interface ActionHandler {

    /** The handler's id, as an action's {@code handler:} names it: dotted lower-case words ({@code identity.users.set-roles}). */
    String id();

    /**
     * The module whose manifest may name this handler ({@code core} for the kernel's own declarations). An action of any other module naming
     * it is not offered. No default: a handler says whose it is.
     */
    String owner();

    /**
     * Every rule of the service for this request, as the person: empty when the change may go ahead. Never changes anything.
     *
     * @param who   the person (the requester again when an approver decides)
     * @param input the request's inputs, already read against the declaration
     */
    List<Problem> check(Principal who, Input input);

    /**
     * The words the person confirms, in plain text, naming the subject and the change ("Give alice the roles admin, analyst; remove viewer").
     * Never a secret, never a stored value the person may not see.
     */
    String summary(Principal who, Input input);

    /**
     * Makes the change, as the person, after the confirmation (and the approvals). The server has called {@link #check} just before; the
     * service's own rules still hold here (a rule that fails now answers {@link Outcome#refused}).
     *
     * @param run where a long action reports its steps ({@link Run#NONE} for a write)
     */
    Outcome apply(Principal who, Input input, Run run);

    /** The record the request concerns, for the audit and the approvals queue ({@code alice}); null when it names none. */
    default String entity(Input input) {
        return null;
    }

    /**
     * Everyone the request changes (the {@link #entity} by default): none of them may approve it, and a request that names one of them while
     * another request naming them waits is refused.
     */
    default List<String> subjects(Input input) {
        String e = entity(input);
        return e == null ? List.of() : List.of(e);
    }

    /**
     * The approvals this site asks for, given the contract's: the contract's by default. A handler may lower it by a site setting it names in
     * {@link #approvalSetting} (said in the start-up log and in each audit event); never raise it above two. A handler whose change needs four
     * eyes by rule holds its own floor here (a contract's {@code approval: none} does not lower it).
     */
    default int approval(int declared) {
        return declared;
    }

    /** The site setting that lowered {@link #approval}, for the audit's words; null when the contract's approval holds. */
    default String approvalSetting() {
        return null;
    }

    /**
     * One problem: the input it concerns ({@code username}, {@code changes[3].roles}) or null for the whole request, and the words (plain
     * text; never a secret).
     */
    record Problem(String field, String message) {
        public static Problem of(String field, String message) {
            return new Problem(field, message);
        }
    }

    /**
     * What an {@link #apply} did: {@code done} with the words the person reads ("alice now has the roles admin, analyst") and, for a
     * {@code compute} action, a typed output record; or refused with the problems (nothing changed).
     */
    record Outcome(boolean done, List<Problem> problems, String words, Map<String, Object> output, String once) {
        public Outcome {
            problems = problems == null ? List.of() : List.copyOf(problems);
            words = words == null ? "" : words;
            output = output == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(output));
        }

        /** An outcome with nothing shown once (every outcome but {@link #shownOnce}). */
        public Outcome(boolean done, List<Problem> problems, String words, Map<String, Object> output) {
            this(done, problems, words, output, null);
        }

        /**
         * Done, with a secret the person sees exactly once ({@code once}): a new API token's text. Only for a contract that declares
         * {@code once:} (a write with a handler and no approval, {@link ActionContract#once()}). The server hands it to the person's host in the
         * confirmed submit answer only, as {@code once: {label, value}} beside the form answer and the changes; it is never written to a log, the
         * audit, a draft, page or application state, an event or a model, and it is not kept: a lost answer means the value was never seen. A
         * value answered for a contract that does not declare {@code once:} (or by a job, a compute or an approved request) is dropped, and the
         * log and the audit say so by the action's name.
         */
        public static Outcome shownOnce(String words, String once) {
            return new Outcome(true, List.of(), words, Map.of(), once);
        }

        /** Names the outcome; never the value shown once. */
        @Override
        public String toString() {
            return "Outcome[done=" + done + ", problems=" + problems.size() + ", words=" + words + ", output=" + output.keySet()
                    + (once == null ? "" : ", once=(hidden)") + "]";
        }

        public static Outcome done(String words) {
            return new Outcome(true, List.of(), words, Map.of());
        }

        public static Outcome done(String words, Map<String, Object> output) {
            return new Outcome(true, List.of(), words, output);
        }

        public static Outcome refused(List<Problem> problems) {
            return new Outcome(false, problems, "", Map.of());
        }
    }

    /**
     * Where a long action reports its steps (job mode, level 1.13): the run's {@link RunContext}, with the step in words as level 1.12 wrote it.
     * A write ignores it ({@link #NONE}).
     */
    interface Run extends RunContext {
        /** A run that records nothing (a write, a compute, a dry run). */
        Run NONE = new Run() {
            @Override
            public void step(int step, int of, String words) {
            }
        };

        /** Step {@code step} of {@code of}, in the handler's words (no row values). */
        void step(int step, int of, String words);

        @Override
        default String runId() {
            return "";
        }

        @Override
        default String runAs() {
            return "";
        }

        @Override
        default boolean cancelled() {
            return false;
        }

        @Override
        default void progress(String words, double fraction) {
        }

        @Override
        default void step(int n, int of) {
            step(n, of, "");
        }

        @Override
        default void log(String line) {
        }
    }

    /**
     * A file a {@code file} input names, as the handler is handed it: the server has checked the handle (the person's, for one of the input's
     * {@code from} contracts, alive, not used) and replaced it with this. Never the handle, never the content's hash.
     *
     * @param name      the client's name as cleaned text (never a path to open)
     * @param bytes     its size
     * @param mediaType the media type the server found by content
     * @param path      where the bytes are, to read only (the server keeps them until the run ends or the upload's keep has passed)
     */
    record UploadedFile(String name, long bytes, String mediaType, java.nio.file.Path path) {
        @Override
        public String toString() {
            return "UploadedFile[" + bytes + " bytes, " + mediaType + "]";
        }
    }

    /**
     * A request's inputs, read against the declaration: only declared names, each of its declared type (text, Boolean, BigDecimal, a list of
     * text, a record as a mapping, records as a list of mappings). {@link #toString} names the inputs given, never a value.
     */
    final class Input {
        private final Map<String, Object> values;
        private final Set<String> secrets;

        /**
         * @param values  the inputs by name (null values are left out)
         * @param secrets the names of the {@code secret} inputs
         */
        public Input(Map<String, Object> values, Set<String> secrets) {
            Map<String, Object> m = new LinkedHashMap<>();
            values.forEach((k, v) -> {
                if (v != null) {
                    m.put(k, v);
                }
            });
            this.values = Collections.unmodifiableMap(m);
            this.secrets = Set.copyOf(secrets);
        }

        /** Whether the request gives the input. */
        public boolean has(String name) {
            return values.containsKey(name);
        }

        /** The names given, in the request's order. */
        public List<String> names() {
            return List.copyOf(values.keySet());
        }

        /** The value, or null when not given. */
        public Object get(String name) {
            return values.get(name);
        }

        /** A text or secret input, or null. */
        public String text(String name) {
            return values.get(name) instanceof String s ? s : null;
        }

        /** A boolean input, or null. */
        public Boolean bool(String name) {
            return values.get(name) instanceof Boolean b ? b : null;
        }

        /** A list input (of text), or null. */
        public List<String> list(String name) {
            if (!(values.get(name) instanceof List<?> l)) {
                return null;
            }
            List<String> out = new ArrayList<>();
            l.forEach(o -> out.add(String.valueOf(o)));
            return List.copyOf(out);
        }

        /** A records input, each record a mapping by field name, or null. */
        public List<Map<String, Object>> records(String name) {
            if (!(values.get(name) instanceof List<?> l)) {
                return null;
            }
            List<Map<String, Object>> out = new ArrayList<>();
            for (Object o : l) {
                Map<String, Object> r = new LinkedHashMap<>();
                if (o instanceof Map<?, ?> m) {
                    m.forEach((k, v) -> r.put(String.valueOf(k), v));
                }
                out.add(Collections.unmodifiableMap(r));
            }
            return List.copyOf(out);
        }

        /** The files a {@code file} input names (one or several), or an empty list. */
        public List<UploadedFile> files(String name) {
            Object v = values.get(name);
            if (v instanceof UploadedFile f) {
                return List.of(f);
            }
            List<UploadedFile> out = new ArrayList<>();
            if (v instanceof List<?> l) {
                l.forEach(o -> {
                    if (o instanceof UploadedFile f) {
                        out.add(f);
                    }
                });
            }
            return List.copyOf(out);
        }

        /** The names of the secret inputs. */
        public Set<String> secrets() {
            return secrets;
        }

        /** The same inputs without the secrets: what may be kept while a request waits, or shown in a dry run. */
        public Input withoutSecrets() {
            Map<String, Object> m = new LinkedHashMap<>(values);
            secrets.forEach(m::remove);
            return new Input(m, secrets);
        }

        /** The inputs that are not secret, as a mapping (what the approvals queue holds). */
        public Map<String, Object> plain() {
            return withoutSecrets().values;
        }

        @Override
        public String toString() {
            return "Input" + values.keySet();
        }
    }
}
