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

/** {@link ReadContract}: {@code reads:} of a module manifest, read and refused as {@code spec/module/reads.schema.json} says. */
@Tag("kernel")
class ReadContractTest {

    private static Map<String, Object> users() {
        Map<String, Object> cols = new LinkedHashMap<>();
        cols.put("username", Map.of("type", "text"));
        cols.put("roles", Map.of("type", "list"));
        cols.put("self", Map.of("type", "boolean", "words", "this row is the reader"));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", "users");
        m.put("title", "Users");
        m.put("key", "username");
        m.put("columns", cols);
        m.put("requires", List.of("admin"));
        m.put("provider", "identity.users");
        m.put("search", List.of("username"));
        return m;
    }

    @Test
    void readsARead() {
        ReadContract r = ReadContract.listOf(List.of(users()), "kernel").get(0);
        assertThat(r.table("kernel")).isEqualTo("kernel.users");
        assertThat(r.columns()).containsOnlyKeys("username", "roles", "self");
        assertThat(r.columns().get("self").words()).isEqualTo("this row is the reader");
        assertThat(r.live()).isFalse();
        assertThat(r.requires()).containsExactly("admin");
        assertThat(ReadContract.listOf(null, "kernel")).isEmpty();
    }

    @Test
    void refusesWhatTheSchemaRefuses() {
        List<Map<String, Object>> bad = new ArrayList<>();
        Map<String, Object> m;
        m = users(); m.put("url", "/api/v1/admin/users"); bad.add(m);                  // a read names no URL
        m = users(); m.put("key", "email"); bad.add(m);                                // the key is a column
        m = users(); m.put("search", List.of("email")); bad.add(m);
        m = users(); m.put("provider", "users"); bad.add(m);                           // not dotted
        m = users(); m.put("columns", Map.of("x", Map.of("type", "blob"))); bad.add(m);
        m = users(); m.remove("title"); bad.add(m);
        for (Map<String, Object> b : bad) {
            assertThatThrownBy(() -> ReadContract.listOf(List.of(b), "kernel")).as(b.toString()).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageStartingWith("kernel: reads[0]");
        }
        assertThatThrownBy(() -> ReadContract.listOf(List.of(users(), users()), "kernel")).hasMessageContaining("declared twice");
    }

    @Test
    void theSchemaNamesTheSameKeys() throws Exception {
        Path schema = Path.of(System.getProperty("user.dir")).resolve("../../spec/module/reads.schema.json").normalize();
        String s = Files.readString(schema);
        String read = s.substring(s.indexOf("\"read\""), s.indexOf("\"column\""));
        TreeSet<String> keys = new TreeSet<>();
        Matcher m = Pattern.compile("\\n {8}\"([a-z-]+)\": \\{").matcher(read);
        while (m.find()) {
            keys.add(m.group(1));
        }
        assertThat(keys).isEqualTo(new TreeSet<>(ReadContract.KEYS));
        assertThat(s).contains("\"enum\": [\"text\", \"integer\", \"number\", \"boolean\", \"date\", \"timestamp\", \"list\"]");
    }
}
