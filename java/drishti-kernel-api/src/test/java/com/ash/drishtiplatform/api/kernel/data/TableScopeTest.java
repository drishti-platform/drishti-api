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
package com.ash.drishtiplatform.api.kernel.data;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** The owner scope of a table: names, per-viewer scope, and cache keys no two owners share. */
@Tag("kernel")
class TableScopeTest {

    @Test
    void personalIdsAreReservedAndOpaque() {
        assertThat(TableScope.isPersonal("personal:sales")).isTrue();
        assertThat(TableScope.isPersonal("personal:")).isFalse();
        assertThat(TableScope.isPersonal("trading.trade")).isFalse();
        assertThat(TableScope.isPersonal(null)).isFalse();
        assertThat(TableScope.personalId("sales")).isEqualTo("personal:sales");
        assertThat(TableScope.personalId("personal:sales")).isEqualTo("personal:sales");
        assertThat(TableScope.localName("personal:sales")).isEqualTo("sales");
        assertThat(TableScope.localName("trading.trade")).isEqualTo("trading.trade");
    }

    @Test
    void aPersonalIdIsTheViewersOwn() {
        assertThat(TableScope.of("personal:sales", "alice")).isEqualTo(TableScope.personal("alice"));
        assertThat(TableScope.of("personal:sales", "bob")).isNotEqualTo(TableScope.of("personal:sales", "alice"));
        assertThat(TableScope.of("trading.trade", "alice")).isEqualTo(TableScope.SHARED);
        assertThatThrownBy(() -> TableScope.of("personal:sales", "")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TableScope.of("personal:sales", null)).isInstanceOf(IllegalArgumentException.class);
        assertThat(TableScope.of("trading.trade", null)).isEqualTo(TableScope.SHARED);
    }

    @Test
    void aJoinOfPersonalAndSharedIsPersonal() {
        assertThat(TableScope.of(List.of("trading.trade", "personal:sales"), "alice")).isEqualTo(TableScope.personal("alice"));
        assertThat(TableScope.of(List.of("trading.trade", "ref.desk"), "alice")).isEqualTo(TableScope.SHARED);
        assertThat(TableScope.SHARED.and(TableScope.personal("alice"))).isEqualTo(TableScope.personal("alice"));
        assertThat(TableScope.personal("alice").and(TableScope.SHARED)).isEqualTo(TableScope.personal("alice"));
        assertThat(TableScope.SHARED.and(TableScope.SHARED)).isEqualTo(TableScope.SHARED);
        assertThatThrownBy(() -> TableScope.personal("alice").and(TableScope.personal("bob"))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void onlyTheOwnerSeesAPersonalTable() {
        assertThat(TableScope.personal("alice").visibleTo("alice")).isTrue();
        assertThat(TableScope.personal("alice").visibleTo("bob")).isFalse();
        assertThat(TableScope.personal("alice").visibleTo(null)).isFalse();
        assertThat(TableScope.SHARED.visibleTo("bob")).isTrue();
    }

    @Test
    void cacheKeysOfTwoOwnersNeverMeet() {
        assertThat(TableScope.SHARED.key()).isEqualTo("shared");
        assertThat(TableScope.personal("alice").key()).isEqualTo("personal:5:alice");
        assertThat(TableScope.personal("alice").key()).isNotEqualTo(TableScope.personal("bob").key());
        // an owner's name cannot be chosen so that its key reads as another's, or as the shared one
        assertThat(TableScope.personal("a|b").key() + "|x").isNotEqualTo(TableScope.personal("a").key() + "|b|x");
        assertThat(TableScope.personal("shared").key()).isNotEqualTo(TableScope.SHARED.key());
        assertThatThrownBy(() -> TableScope.personal(" ")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void isAFinalClassWithFactoriesOnly() {
        assertThat(java.lang.reflect.Modifier.isFinal(TableScope.class.getModifiers())).isTrue();
        assertThat(TableScope.class.isRecord()).isFalse();
        assertThat(TableScope.class.getConstructors()).isEmpty();
        assertThat(TableScope.personal("u1")).isEqualTo(TableScope.personal("u1")).hasSameHashCodeAs(TableScope.personal("u1"));
        assertThat(TableScope.personal("u1")).isNotEqualTo(TableScope.personal("u2")).isNotEqualTo(TableScope.SHARED);
        assertThat(TableScope.SHARED.owner()).isNull();
        assertThat(TableScope.personal("u1").owner()).isEqualTo("u1");
    }
}
