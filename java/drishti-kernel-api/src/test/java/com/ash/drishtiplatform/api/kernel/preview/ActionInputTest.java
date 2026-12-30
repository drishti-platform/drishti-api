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

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** {@link ActionInput} and {@link ActionHandler.Input}: typed inputs of a service action, their limits, and a secret that is never shown. */
@Tag("kernel")
class ActionInputTest {

    private static Map<String, ActionInput> inputs(Map<String, Object> raw) {
        return ActionInput.mapOf(raw, "kernel");
    }

    private static Map<String, Object> m(Object... kv) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            out.put((String) kv[i], kv[i + 1]);
        }
        return out;
    }

    @Test
    void readsEveryType() {
        Map<String, ActionInput> in = inputs(m(
                "username", m("type", "text", "required", true, "max-length", 64),
                "roles", m("type", "list", "values-from", "kernel.roles", "max", 50),
                "password", m("type", "secret", "required", true),
                "enabled", m("type", "boolean"),
                "count", m("type", "integer", "min", 1, "max", 10),
                "changes", m("type", "records", "max", 200, "of", m("username", m("type", "text", "required", true), "roles", m("type", "list")))));
        assertThat(in).containsOnlyKeys("username", "roles", "password", "enabled", "count", "changes");
        assertThat(in.get("password").secret()).isTrue();
        assertThat(in.get("roles").valuesFrom()).isEqualTo("kernel.roles");
        assertThat(in.get("changes").of()).containsOnlyKeys("username", "roles");
        assertThat(in.get("username").maxLength()).isEqualTo(64);
    }

    @Test
    void refusesWhatAContractMayNotSay() {
        List<Map<String, Object>> bad = new ArrayList<>();
        bad.add(m("x", m("type", "blob")));                                                         // no such type
        bad.add(m("x", m("type", "text", "url", "/x")));                                            // unknown key
        bad.add(m("x", m("type", "records", "of", m("a", m("type", "text")))));                     // records without max
        bad.add(m("x", m("type", "records", "max", 201, "of", m("a", m("type", "text")))));         // above one confirmation
        bad.add(m("x", m("type", "records", "max", 5)));                                            // no fields
        bad.add(m("x", m("type", "record", "of", m("p", m("type", "secret")))));                    // a secret inside a record
        bad.add(m("x", m("type", "boolean", "max-length", 3)));
        bad.add(m("x", m("type", "file")));                                                         // a file names its upload contracts
        bad.add(m("X", m("type", "text")));                                                         // not a name
        bad.add(m("x", m("type", "text", "values-from", "roles")));                                 // not <module>.<name>
        for (Map<String, Object> b : bad) {
            assertThatThrownBy(() -> inputs(b)).as(b.toString()).isInstanceOf(IllegalArgumentException.class).hasMessageStartingWith("kernel");
        }
        assertThatThrownBy(() -> inputs(Map.of())).hasMessageContaining("at least one input");
    }

    @Test
    void checksTypesAndLimitsWithoutRepeatingTheValue() {
        Map<String, ActionInput> in = inputs(m(
                "username", m("type", "text", "required", true, "max-length", 8),
                "password", m("type", "secret", "required", true, "max-length", 8),
                "count", m("type", "integer", "min", 1, "max", 10),
                "when", m("type", "date"),
                "roles", m("type", "list", "max", 2)));
        assertThat(in.get("username").problem(null)).isEqualTo("is required");
        assertThat(in.get("username").problem(" ")).isEqualTo("is required");
        assertThat(in.get("username").problem("alice")).isNull();
        assertThat(in.get("username").problem(12)).isEqualTo("is text");
        String secret = "s3cret-marker-0042";
        String why = in.get("password").problem(secret);
        assertThat(why).isEqualTo("is at most 8 characters").doesNotContain(secret);
        assertThat(in.get("count").problem(new BigDecimal("2.5"))).isEqualTo("is a whole number");
        assertThat(in.get("count").problem(new BigDecimal("11"))).isEqualTo("is at most 10");
        assertThat(in.get("count").problem("3")).isEqualTo("is a number");
        assertThat(in.get("when").problem("2026-12-29")).isNull();
        assertThat(in.get("when").problem("29/12/2026")).startsWith("is a date");
        assertThat(in.get("roles").problem(List.of("a", "b", "c"))).isEqualTo("has at most 2 items");
        assertThat(in.get("roles").problem(List.of("a", "a"))).isEqualTo("names an item twice");
        assertThat(in.get("count").problem(null)).as("optional").isNull();
    }

    @Test
    void addressesEachBadRecord() {
        ActionInput changes = inputs(m("changes", m("type", "records", "max", 3,
                "of", m("username", m("type", "text", "required", true), "roles", m("type", "list"))))).get("changes");
        assertThat(changes.problem(List.of())).isEqualTo("holds at least one record");
        assertThat(changes.problem(List.of(m(), m(), m(), m()))).isEqualTo("holds at most 3 records");
        List<Object> body = List.of(m("username", "alice", "roles", List.of("admin")), m("roles", "admin"), m("username", "bob", "desk", "x"));
        assertThat(changes.problem(body)).isNull();
        List<String> where = changes.recordProblems(body).stream().map(p -> p[0] + " " + p[1]).toList();
        assertThat(where).containsExactlyInAnyOrder("changes[1].username is required", "changes[1].roles is a list",
                "changes[2].desk is not a field of changes (it has username, roles)");
    }

    @Test
    void anInputNeverPrintsAValue() {
        String secret = "s3cret-marker-0042";
        ActionHandler.Input in = new ActionHandler.Input(m("username", "alice", "password", secret), Set.of("password"));
        assertThat(in.toString()).isEqualTo("Input[username, password]").doesNotContain(secret).doesNotContain("alice");
        assertThat(in.plain()).containsOnlyKeys("username");
        assertThat(in.withoutSecrets().has("password")).isFalse();
        assertThat(in.text("password")).isEqualTo(secret);
    }

    @Test
    void aFileInputTakesTheHandlesAnUploadAnswered() {
        ActionInput f = inputs(m("file", m("type", "file", "required", true, "from", List.of("loads.file")))).get("file");
        String handle = "u-" + "A".repeat(32);
        assertThat(f.problem(handle)).isNull();
        assertThat(f.problem(List.of(handle, "u-" + "b".repeat(40)))).isNull();
        assertThat(f.problem("trades.jsonl")).as("a file name is no handle").isEqualTo("is a file: the handle the upload answered");
        assertThat(f.problem("u-short")).isEqualTo("is a file: the handle the upload answered");
        assertThat(f.problem(List.of())).isEqualTo("is a file (1 to 64 handles)");
        assertThat(f.problem(null)).isEqualTo("is required");
        assertThat(f.problem(handle + "../x")).as("never a path").isNotNull();
    }
}
