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
package com.ash.drishtiplatform.api.engine.tck;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.api.engine.ColumnSchema;
import com.ash.drishtiplatform.api.engine.Table;
import com.ash.drishtiplatform.api.engine.TableFiles;
import com.ash.drishtiplatform.api.engine.TableSchema;
import com.ash.drishtiplatform.api.engine.host.Budget;
import com.ash.drishtiplatform.api.engine.host.HostControl;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The kit's table files over its one Arrow parent: made on first use, shared by instances, back to nothing after a call. */
class KitTableFilesTest {

    @TempDir
    Path work;

    @Test
    void aWrittenFileIsReadBackAndTheBudgetIsBackToZero() throws Exception {
        KitTableFiles.Parent parent = new KitTableFiles.Parent();
        Budget budget = new Budget(512L << 20);
        TableFiles files = new KitTableFiles(parent, budget, work, "kit-1");
        List<ColumnSchema> cols = List.of(ColumnSchema.of("A", "string", true), ColumnSchema.of("N", "number", true));
        com.ash.drishtiplatform.api.engine.InputTable t = new com.ash.drishtiplatform.api.engine.InputTable() {
            public String name() { return "t"; }
            public boolean present() { return true; }
            public java.util.Set<String> columns() { return java.util.Set.of("A", "N"); }
            public String stamp() { return "s"; }
            public long rows() { return 3; }
            public void scan(com.ash.drishtiplatform.api.engine.Scan scan, com.ash.drishtiplatform.api.engine.BatchSink sink) throws com.ash.drishtiplatform.api.engine.EngineException {
                sink.batch(new com.ash.drishtiplatform.api.engine.Batch() {
                    public int rows() { return 3; }
                    public String[] texts(String c) { return new String[] {"x", "y", null}; }
                    public long[] integers(String c) { return null; }
                    public double[] numbers(String c) { return new double[] {1, 2, 3}; }
                    public boolean[] flags(String c) { return null; }
                    public boolean isNull(String c, int r) { return c.equals("A") && r == 2; }
                });
            }
            public void vectors(com.ash.drishtiplatform.api.engine.VectorScan s, com.ash.drishtiplatform.api.engine.VectorSink k) { throw new UnsupportedOperationException(); }
            public boolean offers(com.ash.drishtiplatform.api.engine.GroupScan s) { return false; }
            public void groups(com.ash.drishtiplatform.api.engine.GroupScan s, com.ash.drishtiplatform.api.engine.BatchSink k) { throw new UnsupportedOperationException(); }
        };
        Path f = work.resolve("o.arrows");
        assertThat(files.write(t, cols, f, 10, HostControl.open()).rows()).isEqualTo(3);
        Table back = files.read(f, new TableSchema("o", cols, List.of(), List.of()), 10, HostControl.open());
        assertThat(back.value("A", 1)).isEqualTo("y");
        assertThat(back.value("A", 2)).isNull();
        assertThat(back.value("N", 2)).isEqualTo(3.0);
        assertThat(back.inPlace()).isTrue();
        assertThat(budget.used()).isZero();
    }
}
