/*
 * Drishti Engine · engines by contract, proven with a JDK only.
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
package com.ash.drishtiplatform.api.engine.host.arrow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ash.drishtiplatform.api.engine.ColumnSchema.Carrier;
import com.ash.drishtiplatform.api.engine.Columns;
import com.ash.drishtiplatform.api.engine.Lease;
import com.ash.drishtiplatform.math.arrow.MappedArrowFile;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

/** {@link MappedColumns} over a file written by pyarrow (two batches, every type, a null in row 1): every carrier, in place, under a lease. */
class MappedColumnsTest {

    private static Path fixture() throws Exception {
        return Path.of(MappedColumnsTest.class.getResource("/arrow/all_types.arrow").toURI());
    }

    @Test
    void everyCarrierReadsInPlace() throws Exception {
        AtomicBoolean open = new AtomicBoolean(true);
        Lease lease = new Lease() {
            @Override public String version() { return "v1"; }
            @Override public boolean open() { return open.get(); }
        };
        try (MappedArrowFile f = MappedArrowFile.open(fixture())) {
            List<Columns> parts = MappedColumns.of(f, lease);
            assertThat(parts).hasSize(2);
            Columns c = parts.get(1);
            assertThat(c.rows()).isEqualTo(3);
            assertThat(c.names()).containsExactly("I", "F", "B", "S", "D", "T", "M", "K", "V");
            assertThat(List.of("I", "F", "B", "S", "D", "T", "M", "K", "V").stream().map(c::carrier).toList()).containsExactly(Carrier.INTEGER,
                    Carrier.NUMBER, Carrier.FLAG, Carrier.TEXT, Carrier.TEXT, Carrier.TEXT, Carrier.TEXT, Carrier.TEXT, Carrier.LIST);
            assertThat(c.isNull("I", 1)).isTrue();
            assertThat(c.isNull("I", 0)).isFalse();
            assertThat(c.validity("I")).isNotNull();
            assertThat(c.flag("B", 0)).isTrue();
            assertThat(c.flag("B", 1)).isFalse();
            assertThat(c.text("S", 0)).isEqualTo("a10");
            assertThat(c.text("S", 1)).isNull();
            assertThat(c.text("S", 2)).isEqualTo("héllo");
            assertThat(c.text("D", 0)).isEqualTo("1970-01-12");
            assertThat(c.text("D", 2)).isEqualTo("2026-12-14");
            assertThat(c.text("T", 2)).isEqualTo("1969-12-31T23:59:59.999995Z");
            assertThat(c.text("M", 0)).isEqualTo("11.50");
            assertThat(c.text("M", 2)).isEqualTo("-0.01");
            assertThat(c.text("K", 0)).isEqualTo("x");
            assertThat(c.text("K", 2)).isEqualTo("y");
            assertThat(c.dictionary("K")).containsExactly("x", "y");
            assertThat(c.codes("K")).isNull();                       // it has a null: read text()
            assertThat(c.list("V", 1).get(0)).isEqualTo(13.0);
            assertThat(c.listValues("V").remaining()).isEqualTo(9);
            assertThat(c.listValues("V").get(8)).isEqualTo(18.0);
            assertThatThrownBy(() -> c.numbers("F")).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("has nulls; read validity()");
            assertThatThrownBy(() -> c.numbers("I")).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("not read as number");
            open.set(false);
            assertThatThrownBy(() -> c.text("S", 0)).isInstanceOf(IllegalStateException.class).hasMessageContaining("ENG-5024");
            assertThatThrownBy(() -> c.listValues("V")).isInstanceOf(IllegalStateException.class).hasMessageContaining("ENG-5024");
        }
    }
}
