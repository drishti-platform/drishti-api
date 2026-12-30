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
        assertThat(action).contains("\"required\": [\"id\", \"title\", \"input\", \"confirm\"]");
        assertThat(action).contains("{ \"required\": [\"form\", \"kind\"], \"not\": { \"required\": [\"handler\"] } }");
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
        for (String mode : List.of("job", "upload")) {
            Map<String, Object> m = setRoles();
            m.put("mode", mode);
            assertThatThrownBy(() -> ActionContract.listOf(List.of(m), "kernel")).hasMessageContaining("comes with level 1.13");
        }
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
}
