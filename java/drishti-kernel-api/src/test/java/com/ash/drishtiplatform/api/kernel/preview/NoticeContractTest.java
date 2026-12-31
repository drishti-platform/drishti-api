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

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** {@link NoticeContract}: {@code notices:} of a module manifest, read, refused, and a raise's fields checked against the kind. */
@Tag("kernel")
class NoticeContractTest {

    private static Map<String, Object> failed() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", "loads.failed");
        m.put("title", "A load failed");
        m.put("fields", Map.of("load", "text", "rows", "integer"));
        m.put("requires", List.of("data-admin"));
        return m;
    }

    @Test
    void readsANoticeKind() {
        NoticeContract n = NoticeContract.listOf(List.of(failed()), "loads").get(0);
        assertThat(n.id()).isEqualTo("loads.failed");
        assertThat(n.title()).isEqualTo("A load failed");
        assertThat(n.fields()).containsEntry("load", "text").containsEntry("rows", "integer");
        assertThat(n.requires()).containsExactly("data-admin");
        assertThat(NoticeContract.listOf(null, "loads")).isEmpty();
    }

    @Test
    void refusesWhatAKindMayNotSay() {
        Map<String, Object> unknown = failed();
        unknown.put("body", "x");
        assertThatThrownBy(() -> NoticeContract.listOf(List.of(unknown), "loads")).hasMessageContaining("unknown key 'body'");
        Map<String, Object> id = failed();
        id.put("id", "Failed");
        assertThatThrownBy(() -> NoticeContract.listOf(List.of(id), "loads")).hasMessageContaining("dotted lower-case words");
        Map<String, Object> type = failed();
        type.put("fields", Map.of("row", "record"));
        assertThatThrownBy(() -> NoticeContract.listOf(List.of(type), "loads")).hasMessageContaining("has the type record");
        Map<String, Object> title = failed();
        title.remove("title");
        assertThatThrownBy(() -> NoticeContract.listOf(List.of(title), "loads")).hasMessageContaining("`title` is required");
        assertThatThrownBy(() -> NoticeContract.listOf(List.of(failed(), failed()), "loads")).hasMessageContaining("declared twice");
        assertThatThrownBy(() -> NoticeContract.listOf(Map.of(), "loads")).hasMessageContaining("is a list");
    }

    @Test
    void aRaiseCarriesOnlyDeclaredFieldsOfTheirTypes() {
        NoticeContract n = NoticeContract.listOf(List.of(failed()), "loads").get(0);
        assertThat(n.problem(Map.of("load", "trades", "rows", 12))).isNull();
        assertThat(n.problem(Map.of("value", 1))).contains("has no field value");
        assertThat(n.problem(Map.of("rows", "twelve"))).contains("is integer");
        assertThat(n.problem(Map.of("load", "x".repeat(501)))).contains("at most 500 characters");
        assertThat(n.problem(Map.of("rows", 1.5))).contains("is integer");
    }
}
