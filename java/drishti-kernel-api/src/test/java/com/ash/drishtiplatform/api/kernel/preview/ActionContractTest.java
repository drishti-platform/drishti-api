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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** {@link ActionContract}: {@code actions:} of a module manifest, read and refused as {@code spec/module/actions.schema.json} says. */
@Tag("kernel")
class ActionContractTest {

    private static Map<String, Object> explain() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", "var-limit.explain-breach");
        m.put("title", "Record a breach explanation");
        m.put("kind", "var-limit");
        m.put("form", "var-limit#explain");
        m.put("input", List.of("explanation"));
        m.put("requires", List.of("risk-manager"));
        m.put("confirm", "Record this explanation on the limit's record");
        return m;
    }

    @Test
    void readsAnActionWithItsDefaults() {
        ActionContract a = ActionContract.listOf(List.of(explain()), "banking").get(0);
        assertThat(a.id()).isEqualTo("var-limit.explain-breach");
        assertThat(a.sutra()).isEqualTo("var-limit");
        assertThat(a.panel()).isEqualTo("explain");
        assertThat(a.form()).isEqualTo("var-limit#explain");
        assertThat(a.input()).containsExactly("explanation");
        assertThat(a.requires()).containsExactly("risk-manager");
        assertThat(a.approval()).isZero();
        assertThat(a.approvalWord()).isEqualTo("none");
        assertThat(a.audit()).as("the id when no audit name").isEqualTo("var-limit.explain-breach");
        assertThat(a.about()).isEmpty();
        assertThat(ActionContract.listOf(null, "banking")).isEmpty();
    }

    @Test
    void approvalIsAWord() {
        Map<String, Object> m = explain();
        m.put("approval", "two");
        assertThat(ActionContract.listOf(List.of(m), "x").get(0).approval()).isEqualTo(2);
        m.put("approval", "2");
        assertThatThrownBy(() -> ActionContract.listOf(List.of(m), "x")).hasMessageContaining("none, one or two");
    }

    @Test
    void refusesWhatTheSchemaRefuses() {
        List<Map<String, Object>> bad = new ArrayList<>();
        Map<String, Object> m;
        m = explain(); m.put("handler", "x.y"); bad.add(m);                        // two targets: a form or a handler, never both
        m = explain(); m.put("url", "/x"); bad.add(m);                             // unknown key: no code, no URL, no query
        m = explain(); m.put("mode", "compute"); bad.add(m);                       // a form action is a write
        m = explain(); m.put("id", "explain"); bad.add(m);                         // not dotted
        m = explain(); m.remove("confirm"); bad.add(m);                            // a person always confirms with words
        m = explain(); m.put("form", "var-limit"); bad.add(m);                     // no panel
        m = explain(); m.put("input", List.of()); bad.add(m);                      // takes nothing
        m = explain(); m.put("input", List.of("explanation", "explanation")); bad.add(m);
        m = explain(); m.put("input", List.of("$.LIMIT_VAR")); bad.add(m);       // a field id, never a path
        m = explain(); m.put("kind", "Var Limit"); bad.add(m);
        m = explain(); m.put("requires", "risk-manager"); bad.add(m);
        for (Map<String, Object> b : bad) {
            assertThatThrownBy(() -> ActionContract.listOf(List.of(b), "banking")).as(b.toString()).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageStartingWith("banking: actions[0]");
        }
        assertThatThrownBy(() -> ActionContract.listOf(List.of(explain(), explain()), "banking")).hasMessageContaining("declared twice");
        assertThatThrownBy(() -> ActionContract.listOf(Map.of("id", "a.b"), "banking")).hasMessageContaining("is a list");
    }

    @Test
    void theSchemaNamesTheSameKeys() throws Exception {
        Path schema = Path.of(System.getProperty("user.dir")).resolve("../../spec/module/actions.schema.json").normalize();
        String s = Files.readString(schema);
        int at = s.indexOf("\"action\"");
        assertThat(at).as("the schema defines one action").isPositive();
        String action = s.substring(at, s.indexOf("\n    \"input\": {"));
        assertThat(action).contains("\"additionalProperties\": false");
        TreeSet<String> keys = new TreeSet<>();
        Matcher m = Pattern.compile("\\n {8}\"([a-z-]+)\": \\{").matcher(action);
        while (m.find()) {
            keys.add(m.group(1));
        }
        assertThat(keys).isEqualTo(new TreeSet<>(ActionContract.KEYS));
        assertThat(action).contains("\"required\": [\"id\", \"title\"]");
        assertThat(action).contains("{ \"required\": [\"form\", \"kind\", \"input\", \"confirm\"]");
        assertThat(action).contains("{ \"required\": [\"mode\", \"accept\", \"max-bytes\", \"keep\"]");
        for (String e : ActionContract.SNIFFED) {
            assertThat(action).as("the schema's accept lists " + e).contains("\"" + e + "\"");
        }
        assertThat(action).contains("\"maxItems\": " + ActionContract.MAX_INPUT);
    }

    private static Map<String, Object> setRoles() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", "kernel.users.set-roles");
        m.put("title", "Change a user's roles");
        m.put("handler", "identity.users.set-roles");
        Map<String, Object> in = new LinkedHashMap<>();
        in.put("username", Map.of("type", "text", "required", true));
        in.put("roles", Map.of("type", "list", "required", true, "values-from", "kernel.roles"));
        m.put("input", in);
        m.put("requires", List.of("admin"));
        m.put("confirm", "Change the roles of this user");
        m.put("approval", "one");
        return m;
    }

    @Test
    void readsAServiceAction() {
        ActionContract a = ActionContract.listOf(List.of(setRoles()), "kernel").get(0);
        assertThat(a.serviceAction()).isTrue();
        assertThat(a.handler()).isEqualTo("identity.users.set-roles");
        assertThat(a.mode()).isEqualTo("write");
        assertThat(a.form()).isNull();
        assertThat(a.kind()).isNull();
        assertThat(a.input()).containsExactly("username", "roles");
        assertThat(a.inputs().get("roles").valuesFrom()).isEqualTo("kernel.roles");
        assertThat(a.approveRequires()).as("the action's requires when absent").containsExactly("admin");
        assertThat(a.secretInputs()).isEmpty();
        ActionContract form = ActionContract.listOf(List.of(explain()), "banking").get(0);
        assertThat(form.serviceAction()).isFalse();
        assertThat(form.mode()).isEqualTo("write");
        assertThat(form.inputs()).isEmpty();
    }

    @Test
    void aSecretAsksForNoApprovalAndLaterModesWait() {
        Map<String, Object> reset = setRoles();
        reset.put("id", "kernel.users.reset-password");
        reset.put("handler", "identity.users.reset-password");
        reset.put("input", Map.of("username", Map.of("type", "text", "required", true), "password", Map.of("type", "secret", "required", true)));
        assertThatThrownBy(() -> ActionContract.listOf(List.of(reset), "kernel")).hasMessageContaining("secret input asks for no approval");
        reset.put("approval", "none");
        assertThat(ActionContract.listOf(List.of(reset), "kernel").get(0).secretInputs()).containsExactly("password");
        Map<String, Object> jobNoTimeout = setRoles();
        jobNoTimeout.put("mode", "job");
        assertThatThrownBy(() -> ActionContract.listOf(List.of(jobNoTimeout), "kernel")).hasMessageContaining("declares its `timeout`");
        Map<String, Object> uploadWithHandler = setRoles();
        uploadWithHandler.put("mode", "upload");
        assertThatThrownBy(() -> ActionContract.listOf(List.of(uploadWithHandler), "kernel")).hasMessageContaining("an upload has no `handler`");
        Map<String, Object> compute = setRoles();
        compute.put("mode", "compute");
        assertThatThrownBy(() -> ActionContract.listOf(List.of(compute), "kernel")).hasMessageContaining("asks for no approval");
        Map<String, Object> neither = setRoles();
        neither.remove("handler");
        assertThatThrownBy(() -> ActionContract.listOf(List.of(neither), "kernel")).hasMessageContaining("exactly one target");
        Map<String, Object> list = setRoles();
        list.put("input", List.of("username"));
        assertThatThrownBy(() -> ActionContract.listOf(List.of(list), "kernel")).hasMessageContaining("is a mapping");
    }

    // ---------------------------------------------------------------------------------------------------- a value shown once

    private static Map<String, Object> issue() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", "kernel.tokens.issue");
        m.put("title", "Make an API token");
        m.put("handler", "kernel.tokens.issue");
        m.put("input", new LinkedHashMap<>(Map.of("name", Map.of("type", "text", "required", true))));
        m.put("confirm", "Make a token");
        m.put("once", "The token's text");
        return m;
    }

    @Test
    void aValueShownOnceOnlyFromAnUnapprovedHandlerWrite() {
        ActionContract a = ActionContract.listOf(List.of(issue()), "kernel").get(0);
        assertThat(a.once()).isEqualTo("The token's text");
        assertThat(a.showsOnce()).isTrue();
        assertThat(ActionContract.listOf(List.of(setRoles()), "kernel").get(0).showsOnce()).isFalse();
        for (String mode : List.of("job", "compute")) {
            Map<String, Object> m = issue();
            m.put("mode", mode);
            if (mode.equals("job")) {
                m.put("timeout", "1h");
            }
            assertThatThrownBy(() -> ActionContract.listOf(List.of(m), "kernel")).as(mode).hasMessageContaining("shown once comes only from a write");
        }
        Map<String, Object> upload = loadFile();
        upload.put("once", "x");
        assertThatThrownBy(() -> ActionContract.listOf(List.of(upload), "kernel")).hasMessageContaining("an upload has no `once`");
        Map<String, Object> form = explain();
        form.put("once", "x");
        assertThatThrownBy(() -> ActionContract.listOf(List.of(form), "kernel")).hasMessageContaining("shown once comes only from a write");
        Map<String, Object> approved = issue();
        approved.put("approval", "one");
        assertThatThrownBy(() -> ActionContract.listOf(List.of(approved), "kernel")).hasMessageContaining("`approval: none`");
        Map<String, Object> records = issue();
        records.put("input", Map.of("changes", Map.of("type", "records", "max", 10, "of", Map.of("username", Map.of("type", "text")))));
        assertThatThrownBy(() -> ActionContract.listOf(List.of(records), "kernel")).hasMessageContaining("`records` input shows no value once");
        for (Object label : java.util.Arrays.asList("", " ", "x".repeat(81), null)) {
            Map<String, Object> m = issue();
            m.put("once", label);
            assertThatThrownBy(() -> ActionContract.listOf(List.of(m), "kernel")).as(String.valueOf(label)).hasMessageContaining("1 to 80 characters");
        }
        Map<String, Object> kebab = issue();
        kebab.put("input", Map.of("display-name", Map.of("type", "text")));
        assertThatThrownBy(() -> ActionContract.listOf(List.of(kebab), "kernel")).as("a Sutra's with: takes no hyphen").hasMessageContaining("snake_case");
        Map<String, Object> snake = issue();
        snake.put("input", Map.of("display_name", Map.of("type", "text")));
        assertThat(ActionContract.listOf(List.of(snake), "kernel").get(0).input()).containsExactly("display_name");
    }

    // ---------------------------------------------------------------------------------------------------- level 1.13: job and upload

    private static Map<String, Object> loadRun() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", "loads.run");
        m.put("title", "Load a file");
        m.put("mode", "job");
        m.put("handler", "loads.run");
        m.put("changes", true);
        m.put("timeout", "2h");
        m.put("input", Map.of("file", Map.of("type", "file", "required", true, "from", List.of("loads.file"))));
        m.put("requires", List.of("data-admin"));
        m.put("confirm", "Load this file into the lake");
        m.put("cancel", List.of("data-admin"));
        m.put("watch", "data-admin");
        m.put("output", Map.of("rows", "integer", "table", "text"));
        return m;
    }

    private static Map<String, Object> loadFile() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", "loads.file");
        m.put("title", "A file to load");
        m.put("mode", "upload");
        m.put("accept", List.of(".jsonl", ".gz", "application/zip"));
        m.put("max-bytes", 2_000_000_000L);
        m.put("max-files", 1);
        m.put("scan", "none");
        m.put("keep", "24h");
        m.put("requires", List.of("data-admin"));
        return m;
    }

    @Test
    void readsAJobWithItsRunKeys() {
        ActionContract a = ActionContract.listOf(List.of(loadRun()), "loads").get(0);
        assertThat(a.isJob()).isTrue();
        assertThat(a.job().timeout()).isEqualTo(java.time.Duration.ofHours(2));
        assertThat(a.job().changes()).isTrue();
        assertThat(a.job().cancel()).containsExactly("data-admin");
        assertThat(a.job().watch()).as("one role may be written bare").containsExactly("data-admin");
        assertThat(a.job().output()).containsEntry("rows", "integer").containsEntry("table", "text");
        assertThat(a.job().resources()).isEqualTo("light");
        assertThat(a.upload()).isNull();
        assertThat(a.takes("file")).isTrue();
    }

    @Test
    void aJobIsRefusedWithoutATimeoutWithASecretOrWithApprovalWhenItChangesNothing() {
        Map<String, Object> noTimeout = loadRun();
        noTimeout.remove("timeout");
        assertThatThrownBy(() -> ActionContract.listOf(List.of(noTimeout), "loads")).hasMessageContaining("declares its `timeout`");
        Map<String, Object> badTimeout = loadRun();
        badTimeout.put("timeout", "forever");
        assertThatThrownBy(() -> ActionContract.listOf(List.of(badTimeout), "loads")).hasMessageContaining("whole number and s, m, h or d");
        Map<String, Object> secret = loadRun();
        secret.put("input", Map.of("token", Map.of("type", "secret", "required", true)));
        assertThatThrownBy(() -> ActionContract.listOf(List.of(secret), "loads")).hasMessageContaining("a job takes no secret");
        Map<String, Object> quiet = loadRun();
        quiet.put("changes", false);
        quiet.put("approval", "one");
        assertThatThrownBy(() -> ActionContract.listOf(List.of(quiet), "loads")).hasMessageContaining("changes nothing");
        Map<String, Object> output = loadRun();
        output.put("output", Map.of("rows", "blob"));
        assertThatThrownBy(() -> ActionContract.listOf(List.of(output), "loads")).hasMessageContaining("`output` rows has the type blob");
        Map<String, Object> resources = loadRun();
        resources.put("resources", "gpu");
        assertThatThrownBy(() -> ActionContract.listOf(List.of(resources), "loads")).hasMessageContaining("`resources` is");
        Map<String, Object> jobKeyOnWrite = setRoles();
        jobKeyOnWrite.put("timeout", "5m");
        assertThatThrownBy(() -> ActionContract.listOf(List.of(jobKeyOnWrite), "kernel")).hasMessageContaining("is a key of a job action");
    }

    @Test
    void readsAnUploadWithoutATarget() {
        ActionContract a = ActionContract.listOf(List.of(loadFile()), "loads").get(0);
        assertThat(a.isUpload()).isTrue();
        assertThat(a.handler()).isNull();
        assertThat(a.form()).isNull();
        assertThat(a.upload().accept()).containsExactly(".jsonl", ".gz", "application/zip");
        assertThat(a.upload().endings()).containsExactly(".jsonl", ".gz", ".zip");
        assertThat(a.upload().maxBytes()).isEqualTo(2_000_000_000L);
        assertThat(a.upload().maxFiles()).isEqualTo(1);
        assertThat(a.upload().scanRequired()).isFalse();
        assertThat(a.upload().keep()).isEqualTo(java.time.Duration.ofHours(24));
        assertThat(a.confirm()).isEmpty();
    }

    @Test
    void anUploadAcceptsOnlyWhatTheServerSniffs() {
        for (Object accept : List.of(List.of(".exe"), List.of("*/*"), List.of("image/*"), List.of(), List.of(".gz", ".gz"))) {
            Map<String, Object> m = loadFile();
            m.put("accept", accept);
            assertThatThrownBy(() -> ActionContract.listOf(List.of(m), "loads")).as(String.valueOf(accept)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("accept");
        }
        Map<String, Object> star = loadFile();
        star.put("accept", List.of("image/*"));
        assertThatThrownBy(() -> ActionContract.listOf(List.of(star), "loads")).hasMessageContaining("accept anything does not exist");
        Map<String, Object> noKeep = loadFile();
        noKeep.remove("keep");
        assertThatThrownBy(() -> ActionContract.listOf(List.of(noKeep), "loads")).hasMessageContaining("`keep`");
        Map<String, Object> approval = loadFile();
        approval.put("approval", "one");
        assertThatThrownBy(() -> ActionContract.listOf(List.of(approval), "loads")).hasMessageContaining("asks for no approval");
        Map<String, Object> files = loadFile();
        files.put("max-files", 65);
        assertThatThrownBy(() -> ActionContract.listOf(List.of(files), "loads")).hasMessageContaining("`max-files` is from 1 to 64");
        Map<String, Object> scan = loadFile();
        scan.put("scan", "maybe");
        assertThatThrownBy(() -> ActionContract.listOf(List.of(scan), "loads")).hasMessageContaining("`scan` is none or required");
        Map<String, Object> input = loadFile();
        input.put("input", Map.of("x", Map.of("type", "text")));
        assertThatThrownBy(() -> ActionContract.listOf(List.of(input), "loads")).hasMessageContaining("an upload has no `input`");
    }

    @Test
    void everyMediaTypeMapsToASniffedEnding() {
        assertThat(ActionContract.SNIFFED).containsAll(ActionContract.MEDIA_TYPES.values());
        assertThat(ActionContract.SNIFFED).allSatisfy(e -> assertThat(e).startsWith(".").isLowerCase());
    }
}
